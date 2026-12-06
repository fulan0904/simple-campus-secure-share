package com.campus.share.controller;

import com.campus.share.entity.FileResource;
import com.campus.share.service.CategoryService;
import com.campus.share.service.FileService;
import com.campus.share.service.InteractionService;
import org.springframework.data.domain.Page;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 首页：关键词模糊搜索（标题/标签/简介）+「学科 - 课程 - 资料类型」分类导航。
 */
@Controller
public class HomeController {

    private final FileService fileService;
    private final CategoryService categoryService;
    private final InteractionService interactionService;

    public HomeController(FileService fileService, CategoryService categoryService,
                          InteractionService interactionService) {
        this.fileService = fileService;
        this.categoryService = categoryService;
        this.interactionService = interactionService;
    }

    @GetMapping("/")
    public String root() {
        return "redirect:/home";
    }

    @GetMapping("/home")
    public String home(@RequestParam(required = false) String q,
                       @RequestParam(required = false) String subject,
                       @RequestParam(required = false) String course,
                       @RequestParam(required = false) String type,
                       @RequestParam(defaultValue = "0") int page,
                       @RequestParam(defaultValue = "10") int size,
                       Authentication auth,
                       Model model) {
        Page<FileResource> pageResult = fileService.browse(q, subject, course, type, page, size);

        // 每份资料的互动统计（点赞 / 收藏 / 评分），供列表展示
        Map<Long, Stats> stats = new LinkedHashMap<>();
        for (FileResource f : pageResult.getContent()) {
            stats.put(f.getId(), new Stats(
                    interactionService.likeCount(f.getId()),
                    interactionService.favoriteCount(f.getId()),
                    interactionService.avgRating(f.getId())));
        }
        model.addAttribute("stats", stats);

        model.addAttribute("files", pageResult.getContent());
        model.addAttribute("pageResult", pageResult);
        model.addAttribute("q", q);
        model.addAttribute("subject", subject);
        model.addAttribute("course", course);
        model.addAttribute("type", type);

        // 分类导航数据
        model.addAttribute("subjects", categoryService.subjects());
        model.addAttribute("types", categoryService.types());
        List<com.campus.share.entity.Category> courses =
                categoryService.coursesOfSubjectName(subject);
        model.addAttribute("courses", courses);

        boolean loggedIn = auth != null && !(auth instanceof AnonymousAuthenticationToken);
        model.addAttribute("loggedIn", loggedIn);
        return "home";
    }

    @GetMapping("/403")
    public String forbidden() {
        return "403";
    }

    /** 单份资料的互动统计（首页列表展示用）。 */
    public record Stats(long likes, long favorites, Double avgRating) {
    }
}
