package com.campus.share.service;

import com.campus.share.entity.DownloadRecord;
import com.campus.share.entity.FileResource;
import com.campus.share.entity.FileStatus;
import com.campus.share.entity.Role;
import com.campus.share.entity.User;
import com.campus.share.repository.DownloadRecordRepository;
import com.campus.share.repository.FileResourceRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 资料服务：上传（校验+哈希+落盘）、检索、下载、删除、审核。
 */
@Service
public class FileService {

    /** 扩展名白名单 */
    private static final Set<String> ALLOWED_EXT = Set.of(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md",
            "jpg", "jpeg", "png", "zip");

    private static final long MAX_SIZE = 20L * 1024 * 1024; // 20MB

    private final FileResourceRepository fileRepository;
    private final DownloadRecordRepository downloadRecordRepository;
    private final InteractionService interactionService;
    private final AuditService auditService;
    private final Path uploadDir;

    public FileService(FileResourceRepository fileRepository,
                       DownloadRecordRepository downloadRecordRepository,
                       InteractionService interactionService,
                       AuditService auditService,
                       @Value("${app.upload-dir:./uploads}") String uploadDir) {
        this.fileRepository = fileRepository;
        this.downloadRecordRepository = downloadRecordRepository;
        this.interactionService = interactionService;
        this.auditService = auditService;
        this.uploadDir = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.uploadDir);
        } catch (IOException e) {
            throw new IllegalStateException("无法创建上传目录: " + this.uploadDir, e);
        }
    }

    /** 多文件上传（含分类/标签元数据），返回成功数量与失败原因列表。 */
    public UploadResult uploadAll(MultipartFile[] files, String title, String description,
                                  String subject, String course, String materialType, String tags,
                                  User owner, String ip) {
        int success = 0;
        List<String> errors = new ArrayList<>();
        if (files == null || files.length == 0) {
            errors.add("请选择要上传的文件");
            return new UploadResult(0, errors);
        }
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                continue;
            }
            try {
                uploadSingle(file, title, description, subject, course, materialType, tags, owner, ip);
                success++;
            } catch (IllegalArgumentException | IllegalStateException e) {
                errors.add((file.getOriginalFilename() == null ? "文件" : file.getOriginalFilename())
                        + "：" + e.getMessage());
            }
        }
        return new UploadResult(success, errors);
    }

    private FileResource uploadSingle(MultipartFile file, String title, String description,
                                      String subject, String course, String materialType, String tags,
                                      User owner, String ip) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请选择要上传的文件");
        }
        String original = sanitizeFileName(file.getOriginalFilename());
        if (original.isEmpty() || original.contains("..")) {
            throw new IllegalArgumentException("非法文件名");
        }
        String ext = getExtension(original);
        if (!ALLOWED_EXT.contains(ext)) {
            throw new IllegalArgumentException("不允许的文件类型: " + (ext.isEmpty() ? "(无扩展名)" : ext));
        }
        if (file.getSize() > MAX_SIZE) {
            throw new IllegalArgumentException("文件超过 20MB 限制");
        }

        // UUID 重命名，避免路径穿越与重名覆盖
        String storedName = UUID.randomUUID().toString().replace("-", "")
                + (ext.isEmpty() ? "" : "." + ext);
        Path target = uploadDir.resolve(storedName).normalize();
        if (!target.startsWith(uploadDir)) {
            throw new IllegalArgumentException("非法存储路径");
        }

        String sha256;
        try (InputStream in = file.getInputStream()) {
            sha256 = sha256(in);
        } catch (IOException e) {
            throw new IllegalStateException("读取文件失败", e);
        }

        try {
            file.transferTo(target.toFile());
        } catch (IOException e) {
            throw new IllegalStateException("保存文件失败", e);
        }

        FileResource f = new FileResource();
        f.setTitle(title == null || title.isBlank() ? original : title.trim());
        f.setDescription(description);
        f.setSubject(trimOrNull(subject));
        f.setCourse(trimOrNull(course));
        f.setMaterialType(trimOrNull(materialType));
        f.setTags(trimOrNull(tags));
        f.setFileName(original);
        f.setStoredName(storedName);
        f.setContentType(file.getContentType() == null ? "application/octet-stream" : file.getContentType());
        f.setFileSize(file.getSize());
        f.setSha256(sha256);
        f.setStatus(FileStatus.PENDING);
        f.setOwner(owner);
        fileRepository.save(f);

        auditService.record(owner.getUsername(), "UPLOAD",
                "上传资料：" + original + "（SHA-256: " + sha256 + "）", ip);
        return f;
    }

    public List<FileResource> visible() {
        return fileRepository.findByStatusOrderByCreatedAtDesc(FileStatus.APPROVED);
    }

    public List<FileResource> pending() {
        return fileRepository.findByStatusOrderByCreatedAtDesc(FileStatus.PENDING);
    }

    public long pendingCount() {
        return fileRepository.countByStatus(FileStatus.PENDING);
    }

    /** 平台资料总数。 */
    public long count() {
        return fileRepository.count();
    }

    /** 按状态统计资料数量。 */
    public long countByStatus(FileStatus status) {
        return fileRepository.countByStatus(status);
    }

    /** 平台总下载量（全部资料下载次数合计）。 */
    public long sumDownloadCount() {
        return fileRepository.sumDownloadCount();
    }

    public List<FileResource> all() {
        return fileRepository.findAllByOrderByCreatedAtDesc();
    }

    public List<FileResource> search(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return visible();
        }
        return fileRepository.searchByTitle(keyword).stream()
                .filter(f -> f.getStatus() == FileStatus.APPROVED)
                .toList();
    }

    public List<FileResource> findByOwner(User owner) {
        return fileRepository.findByOwnerIdOrderByCreatedAtDesc(owner.getId());
    }

    /** 分页查询已审核资料（首页）。 */
    public Page<FileResource> visiblePage(int page, int size) {
        int p = Math.max(page, 0);
        int s = Math.min(Math.max(size, 1), 50);
        return fileRepository.findByStatus(FileStatus.APPROVED,
                PageRequest.of(p, s, Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    /** 分页 + 关键字检索已审核资料。 */
    public Page<FileResource> searchPage(String keyword, int page, int size) {
        return browse(keyword, null, null, null, page, size);
    }

    /**
     * 首页浏览：关键字（标题/标签/简介模糊）+ 学科/课程/资料类型组合过滤。
     */
    public Page<FileResource> browse(String keyword, String subject, String course, String type,
                                     int page, int size) {
        int p = Math.max(page, 0);
        int s = Math.min(Math.max(size, 1), 50);
        PageRequest pr = PageRequest.of(p, s, Sort.by(Sort.Direction.DESC, "createdAt"));
        return fileRepository.browse(FileStatus.APPROVED,
                trimOrNull(keyword), trimOrNull(subject), trimOrNull(course), trimOrNull(type), pr);
    }

    public FileResource get(Long id) {
        return fileRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("资料不存在"));
    }

    public FileResource download(Long id, User user, String ip) {
        FileResource f = get(id);
        boolean isAdmin = user.getRole() == Role.ROLE_ADMIN;
        if (f.getStatus() != FileStatus.APPROVED && !isAdmin) {
            throw new IllegalArgumentException("资料未通过审核，不可下载");
        }
        f.setDownloadCount(f.getDownloadCount() + 1);
        fileRepository.save(f);
        downloadRecordRepository.save(newDownloadRecord(user, f));
        auditService.record(user.getUsername(), "DOWNLOAD", "下载资料：" + f.getFileName(), ip);
        return f;
    }

    /** 编辑资料信息（标题/简介/分类/标签）：上传者本人或管理员。 */
    public FileResource updateInfo(Long id, User user, String title, String description,
                                   String subject, String course, String materialType, String tags, String ip) {
        FileResource f = get(id);
        boolean isAdmin = user.getRole() == Role.ROLE_ADMIN;
        boolean isOwner = f.getOwner().getId().equals(user.getId());
        if (!isAdmin && !isOwner) {
            throw new IllegalArgumentException("无权编辑该资料");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("标题不能为空");
        }
        f.setTitle(title.trim());
        f.setDescription(description);
        f.setSubject(trimOrNull(subject));
        f.setCourse(trimOrNull(course));
        f.setMaterialType(trimOrNull(materialType));
        f.setTags(trimOrNull(tags));
        FileResource saved = fileRepository.save(f);
        auditService.record(user.getUsername(), "UPDATE_FILE", "编辑资料：" + f.getFileName(), ip);
        return saved;
    }

    @org.springframework.transaction.annotation.Transactional
    public void delete(Long id, User user, String ip) {
        FileResource f = get(id);
        boolean isAdmin = user.getRole() == Role.ROLE_ADMIN;
        boolean isOwner = f.getOwner().getId().equals(user.getId());
        if (!isAdmin && !isOwner) {
            throw new IllegalArgumentException("无权删除该资料");
        }
        try {
            Files.deleteIfExists(uploadDir.resolve(f.getStoredName()).normalize());
        } catch (IOException ignored) {
            // 磁盘文件删除失败不影响记录删除
        }
        // 清理收藏/点赞/评论/评分/下载记录，避免悬挂引用
        interactionService.deleteAllForFile(id);
        fileRepository.delete(f);
        auditService.record(user.getUsername(), "DELETE", "删除资料：" + f.getFileName(), ip);
    }

    /** 审核：通过即公开；驳回可填写原因（供上传者查看）。 */
    public FileResource review(Long id, boolean approve, String reason, User admin, String ip) {
        FileResource f = get(id);
        f.setStatus(approve ? FileStatus.APPROVED : FileStatus.REJECTED);
        f.setRejectReason(approve ? null
                : (reason == null || reason.isBlank() ? "不符合共享要求" : reason.trim()));
        fileRepository.save(f);
        auditService.record(admin.getUsername(), "REVIEW",
                (approve ? "通过" : "拒绝") + "审核：" + f.getFileName()
                        + (approve ? "" : "（原因：" + f.getRejectReason() + "）"), ip);
        return f;
    }

    /** 供下载使用：返回文件在磁盘上的安全路径。 */
    public Path resolveStoredFile(FileResource f) {
        Path p = uploadDir.resolve(f.getStoredName()).normalize();
        if (!p.startsWith(uploadDir)) {
            throw new IllegalArgumentException("非法存储路径");
        }
        return p;
    }

    private DownloadRecord newDownloadRecord(User user, FileResource f) {
        DownloadRecord record = new DownloadRecord();
        record.setUser(user);
        record.setFile(f);
        return record;
    }

    /** 去除首尾空白，空白返回 null（便于查询条件判空）。 */
    private String trimOrNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private String sanitizeFileName(String name) {
        if (name == null) {
            return "";
        }
        String n = name.replace('\\', '/');
        int idx = n.lastIndexOf('/');
        if (idx >= 0) {
            n = n.substring(idx + 1);
        }
        return n.trim();
    }

    private String getExtension(String name) {
        int i = name.lastIndexOf('.');
        if (i < 0 || i == name.length() - 1) {
            return "";
        }
        return name.substring(i + 1).toLowerCase();
    }

    private String sha256(InputStream in) throws IOException {
        MessageDigest md;
        try {
            md = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 算法不可用", e);
        }
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) {
            md.update(buf, 0, n);
        }
        byte[] digest = md.digest();
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    /** 多文件上传结果。 */
    public record UploadResult(int successCount, List<String> errors) {
    }
}
