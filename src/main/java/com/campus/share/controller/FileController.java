package com.campus.share.controller;

import com.campus.share.entity.FileResource;
import com.campus.share.entity.FileStatus;
import com.campus.share.entity.Role;
import com.campus.share.entity.User;
import com.campus.share.security.ClientIpUtil;
import com.campus.share.service.CategoryService;
import com.campus.share.service.FileService;
import com.campus.share.service.InteractionService;
import com.campus.share.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 资料上传 / 详情 / 预览 / 下载（含批量）/ 编辑 / 删除 / 互动（收藏、点赞、评分、评论）。
 */
@Controller
@RequestMapping("/files")
public class FileController {

    private final FileService fileService;
    private final UserService userService;
    private final CategoryService categoryService;
    private final InteractionService interactionService;

    public FileController(FileService fileService,
                          UserService userService,
                          CategoryService categoryService,
                          InteractionService interactionService) {
        this.fileService = fileService;
        this.userService = userService;
        this.categoryService = categoryService;
        this.interactionService = interactionService;
    }

    @PostMapping("/upload")
    public String upload(@RequestParam("files") MultipartFile[] files,
                         @RequestParam(required = false) String title,
                         @RequestParam(required = false) String description,
                         @RequestParam(required = false) String subject,
                         @RequestParam(required = false) String course,
                         @RequestParam(required = false) String materialType,
                         @RequestParam(required = false) String tags,
                         Authentication auth,
                         HttpServletRequest request,
                         RedirectAttributes ra) {
        User user = userService.findByUsername(auth.getName());
        FileService.UploadResult result = fileService.uploadAll(
                files, title, description, subject, course, materialType, tags,
                user, ClientIpUtil.getClientIp(request));
        if (result.successCount() > 0) {
            ra.addFlashAttribute("success",
                    "成功上传 " + result.successCount() + " 个文件，等待管理员审核");
        }
        if (!result.errors().isEmpty()) {
            ra.addFlashAttribute("error", String.join("；", result.errors()));
        }
        return "redirect:/profile?tab=uploads";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Authentication auth, Model model) {
        FileResource f = fileService.get(id);
        model.addAttribute("file", f);
        model.addAttribute("comments", interactionService.comments(id));
        model.addAttribute("favoriteCount", interactionService.favoriteCount(id));
        model.addAttribute("likeCount", interactionService.likeCount(id));
        model.addAttribute("avgRating", interactionService.avgRating(id));
        model.addAttribute("ratingCount", interactionService.ratingCount(id));

        boolean loggedIn = auth != null && !(auth instanceof AnonymousAuthenticationToken);
        model.addAttribute("loggedIn", loggedIn);
        if (loggedIn) {
            User user = userService.findByUsername(auth.getName());
            boolean isAdmin = user.getRole() == Role.ROLE_ADMIN;
            boolean isOwner = f.getOwner().getId().equals(user.getId());
            model.addAttribute("canDownload", f.getStatus() == FileStatus.APPROVED || isAdmin);
            model.addAttribute("canDelete", isOwner || isAdmin);
            model.addAttribute("canEdit", isOwner || isAdmin);
            model.addAttribute("hasFavorited", interactionService.hasFavorited(user.getId(), id));
            model.addAttribute("hasLiked", interactionService.hasLiked(user.getId(), id));
            model.addAttribute("myScore", interactionService.myScore(user.getId(), id));
        } else {
            model.addAttribute("canDownload", false);
            model.addAttribute("canDelete", false);
            model.addAttribute("canEdit", false);
        }
        return "file-detail";
    }

    // ---------- 在线预览 ----------

    @GetMapping("/{id}/preview")
    public ResponseEntity<Resource> preview(@PathVariable Long id, Authentication auth) {
        User user = userService.findByUsername(auth.getName());
        FileResource f = fileService.get(id);
        boolean isAdmin = user.getRole() == Role.ROLE_ADMIN;
        boolean isOwner = f.getOwner().getId().equals(user.getId());
        if (f.getStatus() != FileStatus.APPROVED && !isAdmin && !isOwner) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "资料未通过审核，不可预览");
        }
        if (!f.isPreviewable()) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "该类型不支持在线预览");
        }
        Path path = fileService.resolveStoredFile(f);
        Resource resource = new FileSystemResource(path);
        if (!resource.exists()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "文件不存在");
        }
        ContentDisposition cd = ContentDisposition.inline()
                .filename(f.getFileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                .contentType(MediaType.parseMediaType(f.getContentType()))
                .contentLength(f.getFileSize())
                .body(resource);
    }

    // ---------- 下载 ----------

    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable Long id,
                                             Authentication auth,
                                             HttpServletRequest request) {
        User user = userService.findByUsername(auth.getName());
        FileResource f = fileService.download(id, user, ClientIpUtil.getClientIp(request));
        Path path = fileService.resolveStoredFile(f);
        Resource resource = new FileSystemResource(path);
        if (!resource.exists()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "文件不存在");
        }
        ContentDisposition cd = ContentDisposition.attachment()
                .filename(f.getFileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(f.getFileSize())
                .body(resource);
    }

    /** 批量下载：将所选资料打包为 zip（每次下载均计入统计与下载历史）。 */
    @GetMapping("/batch-download")
    public void batchDownload(@RequestParam List<Long> ids,
                              Authentication auth,
                              HttpServletRequest request,
                              HttpServletResponse response) throws IOException {
        if (ids == null || ids.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请先勾选要下载的资料");
        }
        User user = userService.findByUsername(auth.getName());
        String ip = ClientIpUtil.getClientIp(request);

        response.setContentType("application/zip");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename("batch-download.zip", StandardCharsets.UTF_8).build().toString());

        Set<String> usedNames = new HashSet<>();
        try (ZipOutputStream zos = new ZipOutputStream(response.getOutputStream())) {
            for (Long id : ids) {
                try {
                    FileResource f = fileService.download(id, user, ip);
                    Path path = fileService.resolveStoredFile(f);
                    String entryName = f.getId() + "-" + f.getFileName();
                    if (!usedNames.add(entryName)) {
                        continue;
                    }
                    zos.putNextEntry(new ZipEntry(entryName));
                    Files.copy(path, zos);
                    zos.closeEntry();
                } catch (IllegalArgumentException | IOException ignored) {
                    // 单个文件失败（不存在/未过审）不影响其余文件的打包
                }
            }
            zos.finish();
        }
    }

    // ---------- 编辑 ----------

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Authentication auth, Model model) {
        FileResource f = fileService.get(id);
        User user = userService.findByUsername(auth.getName());
        boolean isAdmin = user.getRole() == Role.ROLE_ADMIN;
        boolean isOwner = f.getOwner().getId().equals(user.getId());
        if (!isAdmin && !isOwner) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "无权编辑该资料");
        }
        model.addAttribute("file", f);
        model.addAttribute("subjects", categoryService.subjects());
        model.addAttribute("types", categoryService.types());
        model.addAttribute("allCourses", categoryService.allCourses());
        model.addAttribute("subjectNames", categoryService.subjectNameMap());
        return "file-edit";
    }

    @PostMapping("/{id}/edit")
    public String edit(@PathVariable Long id,
                       @RequestParam String title,
                       @RequestParam(required = false) String description,
                       @RequestParam(required = false) String subject,
                       @RequestParam(required = false) String course,
                       @RequestParam(required = false) String materialType,
                       @RequestParam(required = false) String tags,
                       Authentication auth,
                       HttpServletRequest request,
                       RedirectAttributes ra) {
        try {
            User user = userService.findByUsername(auth.getName());
            fileService.updateInfo(id, user, title, description, subject, course, materialType, tags,
                    ClientIpUtil.getClientIp(request));
            ra.addFlashAttribute("success", "资料信息已更新");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/files/" + id;
    }

    // ---------- 删除 ----------

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id,
                         Authentication auth,
                         HttpServletRequest request,
                         RedirectAttributes ra) {
        User user = userService.findByUsername(auth.getName());
        boolean isAdmin = user.getRole() == Role.ROLE_ADMIN;
        try {
            fileService.delete(id, user, ClientIpUtil.getClientIp(request));
            ra.addFlashAttribute("success", "删除成功");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:" + (isAdmin ? "/admin/files" : "/profile?tab=uploads");
    }

    // ---------- 互动 ----------

    @PostMapping("/{id}/favorite")
    public String favorite(@PathVariable Long id, Authentication auth, RedirectAttributes ra,
                           @RequestParam(required = false) String back) {
        User user = userService.findByUsername(auth.getName());
        FileResource f = fileService.get(id);
        boolean added = interactionService.toggleFavorite(user, f);
        ra.addFlashAttribute("success", added ? "已收藏该资料" : "已取消收藏");
        return redirectBack(id, back);
    }

    @PostMapping("/{id}/like")
    public String like(@PathVariable Long id, Authentication auth, RedirectAttributes ra,
                       @RequestParam(required = false) String back) {
        User user = userService.findByUsername(auth.getName());
        FileResource f = fileService.get(id);
        boolean added = interactionService.toggleLike(user, f);
        ra.addFlashAttribute("success", added ? "已点赞" : "已取消点赞");
        return redirectBack(id, back);
    }

    @PostMapping("/{id}/rate")
    public String rate(@PathVariable Long id,
                       @RequestParam Integer score,
                       Authentication auth,
                       HttpServletRequest request,
                       RedirectAttributes ra) {
        try {
            User user = userService.findByUsername(auth.getName());
            interactionService.rate(user, fileService.get(id), score);
            ra.addFlashAttribute("success", "评分成功，感谢反馈");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/files/" + id;
    }

    @PostMapping("/{id}/comment")
    public String comment(@PathVariable Long id,
                          @RequestParam String content,
                          @RequestParam(required = false) Long parentId,
                          Authentication auth,
                          HttpServletRequest request,
                          RedirectAttributes ra) {
        try {
            User user = userService.findByUsername(auth.getName());
            interactionService.addComment(user, fileService.get(id), content, parentId);
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/files/" + id + "#comments";
    }

    @PostMapping("/{id}/comment/{commentId}/delete")
    public String deleteComment(@PathVariable Long id,
                                @PathVariable Long commentId,
                                Authentication auth,
                                RedirectAttributes ra) {
        try {
            User user = userService.findByUsername(auth.getName());
            interactionService.deleteComment(user, commentId);
            ra.addFlashAttribute("success", "评论已删除");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/files/" + id + "#comments";
    }

    private String redirectBack(Long id, String back) {
        if ("profile-favorites".equals(back)) {
            return "redirect:/profile?tab=favorites";
        }
        return "redirect:/files/" + id;
    }
}
