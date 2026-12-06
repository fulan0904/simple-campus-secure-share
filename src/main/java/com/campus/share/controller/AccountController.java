package com.campus.share.controller;

import com.campus.share.security.ClientIpUtil;
import com.campus.share.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 个人账号相关：修改密码。
 */
@Controller
@RequestMapping("/account")
public class AccountController {

    private final UserService userService;

    public AccountController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/password")
    public String passwordForm() {
        return "password";
    }

    @PostMapping("/password")
    public String changePassword(@RequestParam String oldPassword,
                                 @RequestParam String newPassword,
                                 @RequestParam String confirmPassword,
                                 Authentication auth,
                                 HttpServletRequest request,
                                 RedirectAttributes ra) {
        try {
            if (!newPassword.equals(confirmPassword)) {
                throw new IllegalArgumentException("两次输入的新密码不一致");
            }
            userService.changePassword(auth.getName(), oldPassword, newPassword,
                    ClientIpUtil.getClientIp(request));
            ra.addFlashAttribute("success", "密码修改成功");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/account/password";
    }
}
