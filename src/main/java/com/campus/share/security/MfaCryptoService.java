package com.campus.share.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * TOTP 密钥的 AES-GCM 加密服务。
 * 优先使用环境变量 {@code MFA_ENCRYPTION_KEY}（Base64 编码的 16/24/32 字节密钥）；
 * 未配置时，自动在本地生成 {@code data/mfa.key}（该目录已被 .gitignore 忽略，不会上传）。
 */
@Service
public class MfaCryptoService {

    private static final Logger log = LoggerFactory.getLogger(MfaCryptoService.class);
    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;

    private final SecretKey secretKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public MfaCryptoService(@Value("${app.mfa.encryption-key:}") String configuredKey,
                            @Value("${app.mfa.key-file:./data/mfa.key}") String keyFile) {
        this.secretKey = new SecretKeySpec(loadKey(configuredKey, keyFile), "AES");
    }

    public String encrypt(String plaintext) {
        try {
            byte[] iv = new byte[IV_LENGTH];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(iv.length + ciphertext.length);
            buffer.put(iv);
            buffer.put(ciphertext);
            return Base64.getEncoder().encodeToString(buffer.array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("TOTP 密钥加密失败", e);
        }
    }

    /** 解密失败（如密钥被更换）时返回 null，由调用方降级处理，避免直接抛出 500。 */
    public String decrypt(String ciphertext) {
        if (ciphertext == null || ciphertext.isBlank()) {
            return null;
        }
        try {
            byte[] data = Base64.getDecoder().decode(ciphertext);
            if (data.length <= IV_LENGTH) {
                return null;
            }
            ByteBuffer buffer = ByteBuffer.wrap(data);
            byte[] iv = new byte[IV_LENGTH];
            buffer.get(iv);
            byte[] encrypted = new byte[buffer.remaining()];
            buffer.get(encrypted);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            log.warn("TOTP 密钥解密失败，可能是 MFA_ENCRYPTION_KEY 或 data/mfa.key 被更换");
            return null;
        }
    }

    private byte[] loadKey(String configuredKey, String keyFile) {
        if (configuredKey != null && !configuredKey.isBlank()) {
            byte[] decoded = Base64.getDecoder().decode(configuredKey.trim());
            validateKeyLength(decoded.length);
            return decoded;
        }

        Path path = Paths.get(keyFile);
        try {
            if (Files.exists(path)) {
                byte[] decoded = Base64.getDecoder().decode(Files.readString(path, StandardCharsets.UTF_8).trim());
                validateKeyLength(decoded.length);
                return decoded;
            }
            Files.createDirectories(path.toAbsolutePath().getParent());
            byte[] generated = new byte[32];
            secureRandom.nextBytes(generated);
            String encoded = Base64.getEncoder().encodeToString(generated);
            try {
                Files.writeString(path, encoded, StandardCharsets.US_ASCII, StandardOpenOption.CREATE_NEW);
            } catch (java.nio.file.FileAlreadyExistsException e) {
                // 并发启动时已被其它进程创建，直接读取
                byte[] decoded = Base64.getDecoder().decode(Files.readString(path, StandardCharsets.UTF_8).trim());
                validateKeyLength(decoded.length);
                return decoded;
            }
            log.warn("未配置 MFA_ENCRYPTION_KEY，已自动生成本地密钥文件：{}。请勿删除或提交该文件。", path.toAbsolutePath());
            return generated;
        } catch (java.io.IOException e) {
            throw new IllegalStateException("无法读取或生成 MFA 加密密钥文件：" + path.toAbsolutePath(), e);
        }
    }

    private void validateKeyLength(int length) {
        if (length != 16 && length != 24 && length != 32) {
            throw new IllegalStateException("MFA 加密密钥必须是 Base64 编码的 16/24/32 字节，当前长度：" + length);
        }
    }
}
