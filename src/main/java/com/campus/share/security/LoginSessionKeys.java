package com.campus.share.security;

/**
 * 登录与 MFA 相关的 Session 属性键，避免在多个 Controller 之间散落魔法字符串。
 */
public final class LoginSessionKeys {

    /** 阶段 1 密码校验通过后暂存的 Authentication。 */
    public static final String PENDING_AUTH = "PENDING_AUTHENTICATION";

    /** 是否已通过图形验证码、等待 TOTP 校验。 */
    public static final String MFA_PENDING = "MFA_PENDING";

    /** 绑定 MFA 时暂存的明文密钥（仅存在于服务端 Session，用于展示二维码）。 */
    public static final String MFA_SETUP_SECRET = "MFA_SETUP_SECRET";

    /** 绑定 MFA 密钥的生成时间，用于限制绑定有效期。 */
    public static final String MFA_SETUP_AT = "MFA_SETUP_AT";

    /** 账号锁定的截止时间，用于在登录页显示剩余解锁时间。 */
    public static final String LOCKED_UNTIL = "LOCKED_UNTIL";

    private LoginSessionKeys() {
    }
}
