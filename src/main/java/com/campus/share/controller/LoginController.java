package com.campus.share.controller;

import com.campus.share.repository.UserRepository;
import com.campus.share.security.ClientIpUtil;
import com.campus.share.service.AuditService;
import com.campus.share.service.CaptchaService;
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
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDateTime;

/**
 * 两阶段登录：
 * 阶段 1 —— POST /login/step1 校验账号密码，通过后在 Session 暂存认证结果；
 * 阶段 2 —— GET /login/captcha 展示点选验证码，POST /login/step2 校验验证码后完成登录。
 */
@Controller
public class LoginController {

    private static final String PENDING_AUTH_KEY = "PENDING_AUTHENTICATION";

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final CaptchaService captchaService;
    private final SecurityContextRepository securityContextRepository =
            new HttpSessionSecurityContextRepository();

    @Value("${app.max-login-failures:5}")
    private int maxFailures;

    @Value("${app.lock-duration-minutes:15}")
    private int lockDurationMinutes;

    public LoginController(AuthenticationManager authenticationManager,
                           UserRepository userRepository,
                           AuditService auditService,
                           CaptchaService captchaService) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.captchaService = captchaService;
    }

    /** 阶段 1：账号密码表单页。 */
    @GetMapping("/login")
    public String loginForm() {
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
            session.setAttribute(PENDING_AUTH_KEY, auth);
            return "redirect:/login/captcha";
        } catch (AuthenticationException e) {
            handleFailure(username, e, request);
            return "redirect:/login?error&reason=" + reasonOf(e);
        }
    }

    /** 阶段 2：验证码页面。 */
    @GetMapping("/login/captcha")
    public String captchaForm(HttpSession session, Model model) {
        CaptchaService.CaptchaData data = captchaService.generate();
        captchaService.save(session, data);
        model.addAttribute("captchaTip", data.getTip());
        return "login-captcha";
    }

    /** 阶段 2：校验验证码，通过后提交认证结果完成登录。 */
    @PostMapping("/login/step2")
    public String step2(HttpServletRequest request,
                        HttpServletResponse response,
                        HttpSession session) {
        Authentication auth = (Authentication) session.getAttribute(PENDING_AUTH_KEY);
        if (!captchaService.verify(request, session)) {
            String username = auth != null ? auth.getName() : request.getParameter("username");
            auditService.record(username, "LOGIN_FAILED",
                    "验证码校验失败", ClientIpUtil.getClientIp(request));
            return "redirect:/login/captcha?error";
        }

        session.removeAttribute(PENDING_AUTH_KEY);
        if (auth == null) {
            return "redirect:/login";
        }

        // 提交认证结果到安全上下文并持久化到会话
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
        // 会话固定攻击防护：登录成功后更换会话 ID
        request.changeSessionId();

        String username = auth.getName();
        userRepository.findByUsername(username).ifPresent(u -> {
            u.setFailedAttempts(0);
            u.setLockedUntil(null);
            userRepository.save(u);
        });
        auditService.record(username, "LOGIN_SUCCESS", "登录成功",
                ClientIpUtil.getClientIp(request));
        return "redirect:/home";
    }

    private void handleFailure(String username, AuthenticationException e, HttpServletRequest request) {
        String ip = ClientIpUtil.getClientIp(request);
        String reason = reasonOf(e);
        if (e instanceof BadCredentialsException && username != null && !username.isBlank()) {
            String name = username;
            userRepository.findByUsername(name).ifPresent(u -> {
                int attempts = u.getFailedAttempts() + 1;
                u.setFailedAttempts(attempts);
                if (attempts >= maxFailures) {
                    u.setLockedUntil(LocalDateTime.now().plusMinutes(lockDurationMinutes));
                    u.setFailedAttempts(0);
                }
                userRepository.save(u);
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
