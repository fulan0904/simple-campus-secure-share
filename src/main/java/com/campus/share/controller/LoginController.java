package com.campus.share.controller;

import com.campus.share.entity.User;
import com.campus.share.repository.UserRepository;
import com.campus.share.security.ClientIpUtil;
import com.campus.share.security.LoginSessionKeys;
import com.campus.share.service.AuditService;
import com.campus.share.service.CaptchaService;
import com.campus.share.service.LoginFlowService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;

/**
 * 两阶段登录（账号密码 → 点选验证码）。若用户开启 TOTP，验证码通过后跳转 MFA 校验。
 */
@Controller
public class LoginController {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final CaptchaService captchaService;
    private final LoginFlowService loginFlowService;

    @Value("${app.max-login-failures:5}")
    private int maxFailures;

    @Value("${app.lock-duration-minutes:15}")
    private int lockDurationMinutes;

    public LoginController(AuthenticationManager authenticationManager,
                           UserRepository userRepository,
                           AuditService auditService,
                           CaptchaService captchaService,
                           LoginFlowService loginFlowService) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.captchaService = captchaService;
        this.loginFlowService = loginFlowService;
    }

    /** 阶段 1：账号密码表单页。 */
    @GetMapping("/login")
    public String loginForm(HttpSession session, Model model) {
        Object lockedUntil = session.getAttribute(LoginSessionKeys.LOCKED_UNTIL);
        if (lockedUntil instanceof LocalDateTime) {
            LocalDateTime until = (LocalDateTime) lockedUntil;
            if (until.isAfter(LocalDateTime.now())) {
                model.addAttribute("lockUntilMillis",
                        until.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
            } else {
                session.removeAttribute(LoginSessionKeys.LOCKED_UNTIL);
            }
        }
        return "login";
    }

    /** 阶段 1：校验账号密码，通过后进入验证码阶段。 */
    @PostMapping("/login/step1")
    public String step1(@RequestParam String username,
                        @RequestParam String password,
                        HttpServletRequest request,
                        HttpSession session) {
        try {
            Authentication auth = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, password));
            session.removeAttribute(LoginSessionKeys.LOCKED_UNTIL);
            session.setAttribute(LoginSessionKeys.PENDING_AUTH, auth);
            return "redirect:/login/captcha";
        } catch (AuthenticationException e) {
            handleFailure(username, e, request, session);
            return "redirect:/login?error&reason=" + reasonOf(e);
        }
    }

    /** 阶段 2：验证码页面。 */
    @GetMapping("/login/captcha")
    public String captchaForm(HttpSession session, Model model) {
        CaptchaService.CaptchaData data = captchaService.generate();
        captchaService.save(session, data);
        model.addAttribute("captchaTip", data.getTip());
        // 图片与提示语来自同一份验证码数据，直接内嵌，避免二次请求或缓存导致错位
        model.addAttribute("captchaImage", Base64.getEncoder().encodeToString(data.getImage()));
        return "login-captcha";
    }

    /** 阶段 2：校验验证码，通过后进入 MFA（若已开启）或直接完成登录。 */
    @PostMapping("/login/step2")
    public String step2(HttpServletRequest request,
                        HttpServletResponse response,
                        HttpSession session) {
        Authentication auth = (Authentication) session.getAttribute(LoginSessionKeys.PENDING_AUTH);
        if (!captchaService.verify(request, session)) {
            String username = auth != null ? auth.getName() : request.getParameter("username");
            auditService.record(username, "LOGIN_FAILED",
                    "验证码校验失败", ClientIpUtil.getClientIp(request));
            return "redirect:/login/captcha?error";
        }

        if (auth == null) {
            session.removeAttribute(LoginSessionKeys.PENDING_AUTH);
            return "redirect:/login";
        }

        User user = userRepository.findByUsername(auth.getName()).orElse(null);
        if (user == null) {
            session.removeAttribute(LoginSessionKeys.PENDING_AUTH);
            return "redirect:/login";
        }

        // 已开启 MFA：暂不提交认证，进入 TOTP 校验
        if (user.isMfaEnabled()) {
            session.setAttribute(LoginSessionKeys.MFA_PENDING, Boolean.TRUE);
            return "redirect:/login/mfa";
        }

        loginFlowService.completeLogin(auth, request, response, session, "密码 + 图形验证码");
        return "redirect:/home";
    }

    private void handleFailure(String username, AuthenticationException e,
                               HttpServletRequest request, HttpSession session) {
        String ip = ClientIpUtil.getClientIp(request);
        String reason = reasonOf(e);
        if (username != null && !username.isBlank()) {
            String name = username;
            userRepository.findByUsername(name).ifPresent(u -> {
                if (e instanceof BadCredentialsException) {
                    int attempts = u.getFailedAttempts() + 1;
                    u.setFailedAttempts(attempts);
                    if (attempts >= maxFailures) {
                        u.setLockedUntil(LocalDateTime.now().plusMinutes(lockDurationMinutes));
                        u.setFailedAttempts(0);
                    }
                    userRepository.save(u);
                }
                if (e instanceof LockedException || u.isLocked()) {
                    session.setAttribute(LoginSessionKeys.LOCKED_UNTIL, u.getLockedUntil());
                }
            });
        }
        auditService.record(username, "LOGIN_FAILED",
                "登录失败（原因：" + reason + "，异常：" + e.getClass().getSimpleName() + "）", ip);
    }

    private String reasonOf(AuthenticationException e) {
        if (e instanceof BadCredentialsException) {
            return "bad";
        }
        if (e instanceof LockedException) {
            return "locked";
        }
        if (e instanceof DisabledException) {
            return "disabled";
        }
        return "unknown";
    }
}
