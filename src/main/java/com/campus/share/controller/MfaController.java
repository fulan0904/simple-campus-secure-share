package com.campus.share.controller;

import com.campus.share.entity.User;
import com.campus.share.repository.UserRepository;
import com.campus.share.security.ClientIpUtil;
import com.campus.share.security.LoginSessionKeys;
import com.campus.share.service.AuditService;
import com.campus.share.service.LoginFlowService;
import com.campus.share.service.MfaService;
import com.campus.share.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * 多因子认证：登录阶段的 TOTP 校验 + 个人中心的绑定/关闭。
 */
@Controller
public class MfaController {

    private static final Duration SETUP_EXPIRY = Duration.ofMinutes(10);

    private final UserRepository userRepository;
    private final UserService userService;
    private final MfaService mfaService;
    private final LoginFlowService loginFlowService;
    private final AuditService auditService;
    private final PasswordEncoder passwordEncoder;

    public MfaController(UserRepository userRepository,
                         UserService userService,
                         MfaService mfaService,
                         LoginFlowService loginFlowService,
                         AuditService auditService,
                         PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.mfaService = mfaService;
        this.loginFlowService = loginFlowService;
        this.auditService = auditService;
        this.passwordEncoder = passwordEncoder;
    }

    // ---------- 登录阶段：TOTP 校验 ----------

    @GetMapping("/login/mfa")
    public String loginMfaForm(HttpSession session, Model model) {
        Authentication auth = pendingAuth(session);
        if (auth == null || !Boolean.TRUE.equals(session.getAttribute(LoginSessionKeys.MFA_PENDING))) {
            clearPending(session);
            return "redirect:/login";
        }
        User user = userRepository.findByUsername(auth.getName()).orElse(null);
        if (user == null || !user.isMfaEnabled()) {
            clearPending(session);
            return "redirect:/login";
        }
        model.addAttribute("username", auth.getName());
        return "login-mfa";
    }

    @PostMapping("/login/mfa")
    public String verifyLoginMfa(@RequestParam String code,
                                 HttpServletRequest request,
                                 HttpServletResponse response,
                                 HttpSession session) {
        Authentication auth = pendingAuth(session);
        if (auth == null || !Boolean.TRUE.equals(session.getAttribute(LoginSessionKeys.MFA_PENDING))) {
            clearPending(session);
            return "redirect:/login";
        }
        User user = userRepository.findByUsername(auth.getName()).orElse(null);
        if (user == null || !user.isMfaEnabled()) {
            clearPending(session);
            return "redirect:/login";
        }
        if (user.isMfaLocked()) {
            clearPending(session);
            return "redirect:/login?error&reason=mfa_locked";
        }

        String ip = ClientIpUtil.getClientIp(request);
        boolean recovery = false;
        boolean valid;
        if (code != null && code.trim().matches("\\d{6}")) {
            valid = mfaService.verifyTotp(user, code.trim()) != null;
        } else {
            valid = mfaService.verifyRecoveryCode(user, code);
            recovery = valid;
        }

        if (valid) {
            if (recovery) {
                auditService.record(auth.getName(), "MFA_RECOVERY_USED", "使用一次性恢复码登录", ip);
                loginFlowService.completeLogin(auth, request, response, session, "密码 + 图形验证码 + 恢复码");
            } else {
                loginFlowService.completeLogin(auth, request, response, session, "密码 + 图形验证码 + TOTP");
            }
            return "redirect:/home";
        }

        mfaService.recordFailure(user);
        auditService.record(auth.getName(), "MFA_VERIFY_FAILED", "动态口令/恢复码校验失败", ip);
        if (user.isMfaLocked()) {
            clearPending(session);
            return "redirect:/login?error&reason=mfa_locked";
        }
        return "redirect:/login/mfa?error";
    }

    // ---------- 个人中心：绑定 / 关闭 MFA ----------

    @GetMapping("/account/mfa")
    public String settings(Authentication auth, HttpSession session, Model model) {
        User user = userService.findByUsername(auth.getName());
        model.addAttribute("me", user);
        model.addAttribute("recoveryCodeCount", mfaService.countUnusedRecoveryCodes(user));

        String setupSecret = (String) session.getAttribute(LoginSessionKeys.MFA_SETUP_SECRET);
        if (setupSecret != null && isSetupExpired(session)) {
            clearSetup(session);
            setupSecret = null;
        }
        if (setupSecret != null) {
            model.addAttribute("setupSecret", setupSecret);
            model.addAttribute("qrDataUri", mfaService.buildQrDataUri(user.getUsername(), setupSecret));
        }
        return "mfa";
    }

    @PostMapping("/account/mfa/setup")
    public String startSetup(Authentication auth, HttpSession session, RedirectAttributes ra) {
        User user = userService.findByUsername(auth.getName());
        if (user.isMfaEnabled()) {
            ra.addFlashAttribute("error", "已开启多因子认证，请先关闭后再重新绑定");
            return "redirect:/account/mfa";
        }
        session.setAttribute(LoginSessionKeys.MFA_SETUP_SECRET, mfaService.generateSecret());
        session.setAttribute(LoginSessionKeys.MFA_SETUP_AT, Instant.now());
        return "redirect:/account/mfa?setup";
    }

    @PostMapping("/account/mfa/enable")
    public String enable(@RequestParam String code,
                         Authentication auth,
                         HttpServletRequest request,
                         HttpSession session,
                         Model model,
                         RedirectAttributes ra) {
        User user = userService.findByUsername(auth.getName());
        String secret = (String) session.getAttribute(LoginSessionKeys.MFA_SETUP_SECRET);
        if (user.isMfaEnabled() || secret == null || isSetupExpired(session)) {
            clearSetup(session);
            ra.addFlashAttribute("error", "绑定已过期，请重新开始");
            return "redirect:/account/mfa";
        }
        Long step = mfaService.verifySetupCode(secret, code);
        if (step == null) {
            ra.addFlashAttribute("error", "动态口令错误，请重试");
            return "redirect:/account/mfa?setup";
        }

        mfaService.enable(user, secret, step);
        List<String> recoveryCodes = mfaService.generateRecoveryCodes(user);
        clearSetup(session);
        auditService.record(auth.getName(), "MFA_ENABLED", "开启多因子认证",
                ClientIpUtil.getClientIp(request));

        model.addAttribute("recoveryCodes", recoveryCodes);
        return "mfa-recovery-codes";
    }

    @PostMapping("/account/mfa/disable")
    public String disable(@RequestParam String password,
                          @RequestParam String code,
                          Authentication auth,
                          HttpServletRequest request,
                          RedirectAttributes ra) {
        User user = userService.findByUsername(auth.getName());
        if (!passwordEncoder.matches(password, user.getPassword())) {
            ra.addFlashAttribute("error", "登录密码错误");
            return "redirect:/account/mfa";
        }
        boolean valid = mfaService.isValidTotp(user, code) || mfaService.verifyRecoveryCode(user, code);
        if (!valid) {
            ra.addFlashAttribute("error", "动态口令或恢复码错误");
            return "redirect:/account/mfa";
        }
        mfaService.disable(user);
        auditService.record(auth.getName(), "MFA_DISABLED", "关闭多因子认证",
                ClientIpUtil.getClientIp(request));
        ra.addFlashAttribute("success", "多因子认证已关闭");
        return "redirect:/account/mfa";
    }

    @PostMapping("/account/mfa/cancel")
    public String cancelSetup(HttpSession session) {
        clearSetup(session);
        return "redirect:/account/mfa";
    }

    // ---------- 工具方法 ----------

    private Authentication pendingAuth(HttpSession session) {
        return (Authentication) session.getAttribute(LoginSessionKeys.PENDING_AUTH);
    }

    private void clearPending(HttpSession session) {
        session.removeAttribute(LoginSessionKeys.PENDING_AUTH);
        session.removeAttribute(LoginSessionKeys.MFA_PENDING);
    }

    private void clearSetup(HttpSession session) {
        session.removeAttribute(LoginSessionKeys.MFA_SETUP_SECRET);
        session.removeAttribute(LoginSessionKeys.MFA_SETUP_AT);
    }

    private boolean isSetupExpired(HttpSession session) {
        Instant at = (Instant) session.getAttribute(LoginSessionKeys.MFA_SETUP_AT);
        return at == null || Duration.between(at, Instant.now()).compareTo(SETUP_EXPIRY) > 0;
    }
}
