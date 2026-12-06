package com.campus.share.controller;

import com.campus.share.entity.User;
import com.campus.share.security.ClientIpUtil;
import com.campus.share.service.CategoryService;
import com.campus.share.service.FileService;
import com.campus.share.service.InteractionService;
import com.campus.share.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 个人中心：个人信息（可编辑）、我的上传、收藏列表、下载历史。
 */
@Controller
@RequestMapping("/profile")
public class ProfileController {

    private final UserService userService;
    private final FileService fileService;
    private final CategoryService categoryService;
    private final InteractionService interactionService;

    public ProfileController(UserService userService,
                             FileService fileService,
                             CategoryService categoryService,
                             InteractionService interactionService) {
        this.userService = userService;
        this.fileService = fileService;
        this.categoryService = categoryService;
        this.interactionService = interactionService;
    }

    @GetMapping
    public String profile(@RequestParam(defaultValue = "uploads") String tab,
                          Authentication auth,
                          Model model) {
        User user = userService.findByUsername(auth.getName());
        model.addAttribute("me", user);
        model.addAttribute("tab", tab);

        switch (tab) {
            case "info" -> { /* 个人信息展示/编辑 */ }
            case "favorites" -> model.addAttribute("favorites", interactionService.favoritesOf(user.getId()));
            case "history" -> model.addAttribute("history", interactionService.historyOf(user.getId()));
            default -> {
                model.addAttribute("myFiles", fileService.findByOwner(user));
                model.addAttribute("subjects", categoryService.subjects());
                model.addAttribute("types", categoryService.types());
                model.addAttribute("allCourses", categoryService.allCourses());
                model.addAttribute("subjectNames", categoryService.subjectNameMap());
            }
        }
        return "profile";
    }

    @PostMapping("/update")
    public String update(@RequestParam(required = false) String nickname,
                         @RequestParam(required = false) String email,
                         Authentication auth,
                         HttpServletRequest request,
                         RedirectAttributes ra) {
        try {
            userService.updateProfile(auth.getName(), nickname, email, ClientIpUtil.getClientIp(request));
            ra.addFlashAttribute("success", "个人信息已更新");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/profile?tab=info";
    }
}
