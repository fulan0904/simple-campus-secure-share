package com.campus.share.security;

import com.campus.share.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 越权访问处理：写审计日志后跳转到 403 页。
 */
@Component
public class CustomAccessDeniedHandler implements AccessDeniedHandler {

    private final AuditService auditService;

    public CustomAccessDeniedHandler(AuditService auditService) {
        this.auditService = auditService;
    }

    @Override
    public void handle(HttpServletRequest request,
                       HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = (auth != null && auth.isAuthenticated()) ? auth.getName() : "anonymous";
        auditService.record(username, "ACCESS_DENIED",
                "越权访问：" + request.getRequestURI(), ClientIpUtil.getClientIp(request));
        response.sendRedirect("/403");
    }
}
