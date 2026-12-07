package com.campus.share.service;

import com.campus.share.entity.MfaRecoveryCode;
import com.campus.share.entity.User;
import com.campus.share.repository.MfaRecoveryCodeRepository;
import com.campus.share.repository.UserRepository;
import com.campus.share.security.MfaCryptoService;
import dev.samstevens.totp.code.CodeGenerator;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.HashingAlgorithm;
import dev.samstevens.totp.exceptions.CodeGenerationException;
import dev.samstevens.totp.exceptions.QrGenerationException;
import dev.samstevens.totp.qr.QrData;
import dev.samstevens.totp.qr.ZxingPngQrGenerator;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import dev.samstevens.totp.secret.SecretGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * TOTP 多因子认证服务：密钥生成、二维码、口令校验、防重放、失败锁定与一次性恢复码。
 */
@Service
public class MfaService {

    private static final Logger log = LoggerFactory.getLogger(MfaService.class);
    private static final int PERIOD_SECONDS = 30;
    private static final int CODE_DIGITS = 6;
    private static final int RECOVERY_CODE_COUNT = 10;
    private static final String RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final UserRepository userRepository;
    private final MfaRecoveryCodeRepository recoveryCodeRepository;
    private final PasswordEncoder passwordEncoder;
    private final MfaCryptoService cryptoService;
    private final AuditService auditService;

    private final SecretGenerator secretGenerator = new DefaultSecretGenerator();
    private final CodeGenerator codeGenerator = new DefaultCodeGenerator(HashingAlgorithm.SHA1, CODE_DIGITS);
    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${app.mfa.issuer:Campus Secure Share}")
    private String issuer;

    @Value("${app.mfa.allowed-time-offset:1}")
    private int allowedTimeOffset;

    @Value("${app.mfa.max-failed-attempts:5}")
    private int maxFailedAttempts;

    @Value("${app.mfa.lock-minutes:15}")
    private int lockMinutes;

    public MfaService(UserRepository userRepository,
                      MfaRecoveryCodeRepository recoveryCodeRepository,
                      PasswordEncoder passwordEncoder,
                      MfaCryptoService cryptoService,
                      AuditService auditService) {
        this.userRepository = userRepository;
        this.recoveryCodeRepository = recoveryCodeRepository;
        this.passwordEncoder = passwordEncoder;
        this.cryptoService = cryptoService;
        this.auditService = auditService;
    }

    // ---------- 密钥与二维码 ----------

    public String generateSecret() {
        return secretGenerator.generate();
    }

    public String buildQrDataUri(String username, String secret) {
        QrData data = new QrData.Builder()
                .label(issuer + ":" + username)
                .secret(secret)
                .issuer(issuer)
                .algorithm(HashingAlgorithm.SHA1)
                .digits(CODE_DIGITS)
                .period(PERIOD_SECONDS)
                .build();
        ZxingPngQrGenerator generator = new ZxingPngQrGenerator();
        generator.setImageSize(240);
        try {
            byte[] png = generator.generate(data);
            return "data:" + generator.getImageMimeType() + ";base64," +
                    Base64.getEncoder().encodeToString(png);
        } catch (QrGenerationException e) {
            throw new IllegalStateException("二维码生成失败", e);
        }
    }

    // ---------- TOTP 校验 ----------

    /** 校验用户输入的 6 位动态码；成功返回命中的时间步，失败返回 null。 */
    @Transactional
    public Long verifyTotp(User user, String code) {
        if (user == null || !user.isMfaEnabled() || user.getMfaSecret() == null) {
            return null;
        }
        String secret = cryptoService.decrypt(user.getMfaSecret());
        if (secret == null) {
            return null;
        }
        Long step = verifyTotp(secret, code, user.getMfaLastUsedStep());
        if (step != null) {
            user.setMfaLastUsedStep(step);
            userRepository.save(user);
        }
        return step;
    }

    /** 忽略防重放校验（用于关闭 MFA 等敏感操作，仍需额外校验密码）。 */
    public boolean isValidTotp(User user, String code) {
        if (user == null || !user.isMfaEnabled() || user.getMfaSecret() == null) {
            return false;
        }
        String secret = cryptoService.decrypt(user.getMfaSecret());
        return secret != null && verifyTotp(secret, code, null) != null;
    }

    /** 绑定前校验（无历史时间步）。 */
    public Long verifySetupCode(String secret, String code) {
        return verifyTotp(secret, code, null);
    }

    private Long verifyTotp(String secret, String code, Long lastUsedStep) {
        if (secret == null || code == null) {
            return null;
        }
        String normalized = code.trim();
        if (!normalized.matches("\\d{" + CODE_DIGITS + "}")) {
            return null;
        }
        long currentStep = Instant.now().getEpochSecond() / PERIOD_SECONDS;
        for (int offset = -allowedTimeOffset; offset <= allowedTimeOffset; offset++) {
            long step = currentStep + offset;
            if (step < 0) {
                continue;
            }
            // 防重放：同一时间步只能成功一次
            if (lastUsedStep != null && step <= lastUsedStep) {
                continue;
            }
            try {
                String expected = codeGenerator.generate(secret, step);
                if (constantTimeEquals(expected, normalized)) {
                    return step;
                }
            } catch (CodeGenerationException e) {
                log.warn("TOTP 口令生成失败：{}", e.getMessage());
            }
        }
        return null;
    }

    private boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                b.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }

    // ---------- 开启 / 关闭 / 重置 ----------

    @Transactional
    public void enable(User user, String secret, long timeStep) {
        user.setMfaSecret(cryptoService.encrypt(secret));
        user.setMfaEnabled(true);
        user.setMfaLastUsedStep(timeStep);
        user.setMfaFailedAttempts(0);
        user.setMfaLockedUntil(null);
        userRepository.save(user);
    }

    @Transactional
    public void disable(User user) {
        user.setMfaEnabled(false);
        user.setMfaSecret(null);
        user.setMfaLastUsedStep(null);
        user.setMfaFailedAttempts(0);
        user.setMfaLockedUntil(null);
        userRepository.save(user);
        recoveryCodeRepository.deleteAll(recoveryCodeRepository.findByUser(user));
    }

    @Transactional
    public void reset(Long userId, String operator, String ip) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        disable(user);
        auditService.record(operator, "MFA_RESET", "管理员重置用户多因子认证：" + user.getUsername(), ip);
    }

    // ---------- 失败锁定 ----------

    @Transactional
    public void recordFailure(User user) {
        int attempts = user.getMfaFailedAttempts() + 1;
        user.setMfaFailedAttempts(attempts);
        if (attempts >= maxFailedAttempts) {
            user.setMfaLockedUntil(LocalDateTime.now().plusMinutes(lockMinutes));
            user.setMfaFailedAttempts(0);
        }
        userRepository.save(user);
    }

    // ---------- 一次性恢复码 ----------

    @Transactional
    public List<String> generateRecoveryCodes(User user) {
        recoveryCodeRepository.deleteAll(recoveryCodeRepository.findByUser(user));

        Set<String> rawCodes = new LinkedHashSet<>();
        while (rawCodes.size() < RECOVERY_CODE_COUNT) {
            rawCodes.add(generateRecoveryCode());
        }

        List<MfaRecoveryCode> entities = new ArrayList<>();
        for (String raw : rawCodes) {
            MfaRecoveryCode code = new MfaRecoveryCode();
            code.setUser(user);
            code.setCodeHash(passwordEncoder.encode(raw));
            code.setUsed(false);
            entities.add(code);
        }
        recoveryCodeRepository.saveAll(entities);
        return new ArrayList<>(rawCodes);
    }

    @Transactional
    public boolean verifyRecoveryCode(User user, String raw) {
        String normalized = normalizeRecoveryCode(raw);
        if (normalized == null) {
            return false;
        }
        for (MfaRecoveryCode code : recoveryCodeRepository.findByUserAndUsedFalseOrderByIdAsc(user)) {
            if (passwordEncoder.matches(normalized, code.getCodeHash())) {
                code.setUsed(true);
                recoveryCodeRepository.save(code);
                return true;
            }
        }
        return false;
    }

    public long countUnusedRecoveryCodes(User user) {
        return recoveryCodeRepository.countByUserAndUsedFalse(user);
    }

    private String generateRecoveryCode() {
        StringBuilder sb = new StringBuilder(8);
        for (int i = 0; i < 8; i++) {
            sb.append(RECOVERY_ALPHABET.charAt(secureRandom.nextInt(RECOVERY_ALPHABET.length())));
        }
        String raw = sb.toString();
        return raw.substring(0, 4) + "-" + raw.substring(4);
    }

    private String normalizeRecoveryCode(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.trim().toUpperCase().replaceAll("[^A-Z2-9]", "");
        if (cleaned.length() != 8) {
            return null;
        }
        return cleaned.substring(0, 4) + "-" + cleaned.substring(4);
    }
}
