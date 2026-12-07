package com.campus.share.service;

import com.campus.share.repository.UserRepository;
import com.campus.share.security.ClientIpUtil;
import com.campus.share.security.LoginSessionKeys;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;

/**
 * 登录最终阶段统一收口：无论是否经过 TOTP，最终都在这里提交认证、更换会话并清空暂存状态。
 */
@Service
public class LoginFlowService {

    private final SecurityContextRepository securityContextRepository =
            new HttpSessionSecurityContextRepository();

    private final UserRepository userRepository;
    private final AuditService auditService;

    public LoginFlowService(UserRepository userRepository, AuditService auditService) {
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    public void completeLogin(Authentication auth,
                              HttpServletRequest request,
                              HttpServletResponse response,
                              HttpSession session,
                              String method) {
        session.removeAttribute(LoginSessionKeys.PENDING_AUTH);
        session.removeAttribute(LoginSessionKeys.MFA_PENDING);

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
            u.setMfaFailedAttempts(0);
            u.setMfaLockedUntil(null);
            userRepository.save(u);
        });
        auditService.record(username, "LOGIN_SUCCESS", "登录成功（" + method + "）",
                ClientIpUtil.getClientIp(request));
    }
}
