package com.campus.share.controller;

import com.campus.share.entity.User;
import com.campus.share.security.ClientIpUtil;
import com.campus.share.service.AuditService;
import com.campus.share.service.CategoryService;
import com.campus.share.service.FileService;
import com.campus.share.service.InteractionService;
import com.campus.share.service.MfaService;
import com.campus.share.service.UserService;
import com.campus.share.entity.CategoryType;
import com.campus.share.entity.FileStatus;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 管理员：数据概览、用户管理（封禁/角色）、资料审核（驳回原因）、分类管理、安全日志。
 */
@Controller
@RequestMapping("/admin")
public class AdminController {

    private final UserService userService;
    private final FileService fileService;
    private final AuditService auditService;
    private final CategoryService categoryService;
    private final InteractionService interactionService;
    private final MfaService mfaService;

    public AdminController(UserService userService,
                           FileService fileService,
                           AuditService auditService,
                           CategoryService categoryService,
                           InteractionService interactionService,
                           MfaService mfaService) {
        this.userService = userService;
        this.fileService = fileService;
        this.auditService = auditService;
        this.categoryService = categoryService;
        this.interactionService = interactionService;
        this.mfaService = mfaService;
    }

    @GetMapping
    public String index() {
        return "admin";
    }

    // ---------- 用户管理 ----------

    @GetMapping("/users")
    public String users(Model model) {
        model.addAttribute("users", userService.listUsers());
        return "admin-users";
    }

    @PostMapping("/users/{id}/toggle")
    public String toggleUser(@PathVariable Long id,
                             Authentication auth,
                             HttpServletRequest request,
                             RedirectAttributes ra) {
        try {
            userService.toggleEnabled(id, auth.getName(), ClientIpUtil.getClientIp(request));
            ra.addFlashAttribute("success", "操作成功");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/role")
    public String changeRole(@PathVariable Long id,
                             @RequestParam String role,
                             Authentication auth,
                             HttpServletRequest request,
                             RedirectAttributes ra) {
        try {
            userService.changeRole(id, role, auth.getName(), ClientIpUtil.getClientIp(request));
            ra.addFlashAttribute("success", "角色已调整");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/mfa-reset")
    public String resetMfa(@PathVariable Long id,
                           Authentication auth,
                           HttpServletRequest request,
                           RedirectAttributes ra) {
        try {
            mfaService.reset(id, auth.getName(), ClientIpUtil.getClientIp(request));
            ra.addFlashAttribute("success", "已重置该用户的 MFA，用户下次登录需重新绑定");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/users";
    }

    // ---------- 资料审核 ----------

    @GetMapping("/files")
    public String files(Model model) {
        model.addAttribute("files", fileService.all());
        return "admin-files";
    }

    @PostMapping("/files/{id}/review")
    public String review(@PathVariable Long id,
                         @RequestParam boolean approve,
                         @RequestParam(required = false) String reason,
                         Authentication auth,
                         HttpServletRequest request,
                         RedirectAttributes ra) {
        try {
            User admin = userService.findByUsername(auth.getName());
            fileService.review(id, approve, reason, admin, ClientIpUtil.getClientIp(request));
            ra.addFlashAttribute("success", approve ? "审核通过" : "已驳回");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/files";
    }

    // ---------- 分类管理 ----------

    @GetMapping("/categories")
    public String categories(Model model) {
        model.addAttribute("subjects", categoryService.subjects());
        model.addAttribute("types", categoryService.types());
        model.addAttribute("allCourses", categoryService.allCourses());
        model.addAttribute("subjectNames", categoryService.subjectNameMap());
        return "admin-categories";
    }

    @PostMapping("/categories/add")
    public String addCategory(@RequestParam String type,
                              @RequestParam String name,
                              @RequestParam(required = false) Long parentId,
                              RedirectAttributes ra) {
        try {
            CategoryType t = CategoryType.valueOf(type);
            categoryService.create(t, name, parentId);
            ra.addFlashAttribute("success", "分类已添加");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/categories";
    }

    @PostMapping("/categories/{id}/rename")
    public String renameCategory(@PathVariable Long id,
                                 @RequestParam String name,
                                 RedirectAttributes ra) {
        try {
            categoryService.rename(id, name);
            ra.addFlashAttribute("success", "分类已重命名");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/categories";
    }

    @PostMapping("/categories/{id}/delete")
    public String deleteCategory(@PathVariable Long id,
                                 RedirectAttributes ra) {
        try {
            categoryService.delete(id);
            ra.addFlashAttribute("success", "分类已删除");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/categories";
    }

    // ---------- 数据概览 ----------

    @GetMapping("/stats")
    public String stats(Model model) {
        long pending = fileService.pendingCount();
        long approved = fileService.countByStatus(FileStatus.APPROVED);
        long rejected = fileService.countByStatus(FileStatus.REJECTED);
        long reviewTotal = pending + approved + rejected;

        int pendingPct = percent(pending, reviewTotal);
        int approvedPct = percent(approved, reviewTotal);
        int pendingEnd = pendingPct;
        int approvedEnd = Math.min(100, pendingEnd + approvedPct);
        int rejectedPct = reviewTotal == 0 ? 0 : 100 - approvedEnd;

        long favorite = interactionService.totalFavorites();
        long like = interactionService.totalLikes();
        long comment = interactionService.totalComments();
        long rating = interactionService.totalRatings();
        long interactionMax = Math.max(Math.max(favorite, like), Math.max(comment, rating));

        model.addAttribute("userCount", userService.count());
        model.addAttribute("fileCount", fileService.count());
        model.addAttribute("pendingCount", pending);
        model.addAttribute("approvedCount", approved);
        model.addAttribute("rejectedCount", rejected);
        model.addAttribute("reviewTotal", reviewTotal);
        model.addAttribute("pendingPercent", pendingPct);
        model.addAttribute("approvedPercent", approvedPct);
        model.addAttribute("rejectedPercent", rejectedPct);
        model.addAttribute("pendingEnd", pendingEnd);
        model.addAttribute("approvedEnd", approvedEnd);
        model.addAttribute("totalDownloads", fileService.sumDownloadCount());
        model.addAttribute("favoriteCount", favorite);
        model.addAttribute("likeCount", like);
        model.addAttribute("commentCount", comment);
        model.addAttribute("ratingCount", rating);
        model.addAttribute("favoritePercent", percent(favorite, interactionMax));
        model.addAttribute("likePercent", percent(like, interactionMax));
        model.addAttribute("commentPercent", percent(comment, interactionMax));
        model.addAttribute("ratingPercent", percent(rating, interactionMax));
        return "admin-stats";
    }

    private int percent(long value, long total) {
        if (total <= 0) {
            return 0;
        }
        return (int) Math.round(value * 100.0 / total);
    }

    @GetMapping("/logs")
    public String logs(Model model) {
        model.addAttribute("logs", auditService.recent());
        return "admin-logs";
    }
}
