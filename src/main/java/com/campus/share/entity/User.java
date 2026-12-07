package com.campus.share.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * 用户实体。密码以 BCrypt 哈希存储，禁止明文。
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String username;

    /** BCrypt 哈希后的密码 */
    @Column(nullable = false, length = 100)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role = Role.ROLE_USER;

    /** 是否启用（管理员可禁用） */
    @Column(nullable = false)
    private boolean enabled = true;

    /** 连续登录失败次数 */
    @Column(nullable = false)
    private int failedAttempts = 0;

    /** 账号锁定截止时间，null 表示未锁定 */
    private LocalDateTime lockedUntil;

    /** 昵称（可选，个人中心可改） */
    @Column(length = 32)
    private String nickname;

    /** 邮箱（可选，个人中心可改） */
    @Column(length = 128)
    private String email;

    /** 是否开启 TOTP 多因子认证 */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean mfaEnabled = false;

    /** AES-GCM 加密后的 TOTP 密钥，禁止明文存储 */
    @Column(length = 512)
    private String mfaSecret;

    /** 上次成功验证的 TOTP 时间步，用于防止同一口令重放 */
    private Long mfaLastUsedStep;

    /** MFA 连续验证失败次数 */
    @Column(nullable = false, columnDefinition = "integer default 0")
    private int mfaFailedAttempts = 0;

    /** MFA 锁定截止时间，null 表示未锁定 */
    private LocalDateTime mfaLockedUntil;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public boolean isLocked() {
        return lockedUntil != null && lockedUntil.isAfter(LocalDateTime.now());
    }

    public boolean isMfaLocked() {
        return mfaLockedUntil != null && mfaLockedUntil.isAfter(LocalDateTime.now());
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public int getFailedAttempts() { return failedAttempts; }
    public void setFailedAttempts(int failedAttempts) { this.failedAttempts = failedAttempts; }

    public LocalDateTime getLockedUntil() { return lockedUntil; }
    public void setLockedUntil(LocalDateTime lockedUntil) { this.lockedUntil = lockedUntil; }

    public String getNickname() { return nickname; }
    public void setNickname(String nickname) { this.nickname = nickname; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public boolean isMfaEnabled() { return mfaEnabled; }
    public void setMfaEnabled(boolean mfaEnabled) { this.mfaEnabled = mfaEnabled; }

    public String getMfaSecret() { return mfaSecret; }
    public void setMfaSecret(String mfaSecret) { this.mfaSecret = mfaSecret; }

    public Long getMfaLastUsedStep() { return mfaLastUsedStep; }
    public void setMfaLastUsedStep(Long mfaLastUsedStep) { this.mfaLastUsedStep = mfaLastUsedStep; }

    public int getMfaFailedAttempts() { return mfaFailedAttempts; }
    public void setMfaFailedAttempts(int mfaFailedAttempts) { this.mfaFailedAttempts = mfaFailedAttempts; }

    public LocalDateTime getMfaLockedUntil() { return mfaLockedUntil; }
    public void setMfaLockedUntil(LocalDateTime mfaLockedUntil) { this.mfaLockedUntil = mfaLockedUntil; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
