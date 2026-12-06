package com.campus.share.config;

import com.campus.share.service.FileService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * 全局模型属性：
 * 1. currentPath —— 当前请求路径，用于导航栏高亮当前所在页面；
 * 2. pendingCount —— 待审核资料数量，用于管理后台「资料审核」提醒徽标。
 */
@ControllerAdvice
public class GlobalModelAdvice {

    private final FileService fileService;

    public GlobalModelAdvice(FileService fileService) {
        this.fileService = fileService;
    }

    @ModelAttribute
    public void addCommonAttributes(Model model, Authentication auth, HttpServletRequest request) {
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        if (ctx != null && !ctx.isEmpty() && uri.startsWith(ctx)) {
            uri = uri.substring(ctx.length());
        }
        model.addAttribute("currentPath", uri);
        if (auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"))) {
            model.addAttribute("pendingCount", fileService.pendingCount());
        }
    }
}
