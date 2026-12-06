package com.campus.share.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * 学习资料实体。
 * 存储名使用 UUID，原始文件名与摘要单独记录，防止路径穿越并保证完整性。
 */
@Entity
@Table(name = "file_resource")
public class FileResource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 资料标题 */
    @Column(nullable = false, length = 128)
    private String title;

    /** 资料描述 */
    @Column(length = 512)
    private String description;

    /** 原始文件名 */
    @Column(nullable = false, length = 255)
    private String fileName;

    /** 磁盘存储名（UUID），不含路径 */
    @Column(nullable = false, unique = true, length = 64)
    private String storedName;

    @Column(nullable = false, length = 100)
    private String contentType;

    @Column(nullable = false)
    private long fileSize;

    /** 文件 SHA-256 摘要 */
    @Column(nullable = false, length = 64)
    private String sha256;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FileStatus status = FileStatus.PENDING;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    /** 所属学科门类（分类名称快照） */
    @Column(length = 64)
    private String subject;

    /** 所属课程（分类名称快照） */
    @Column(length = 64)
    private String course;

    /** 资料类型：课件/真题/笔记/习题（分类名称快照） */
    @Column(length = 32)
    private String materialType;

    /** 标签，逗号分隔 */
    @Column(length = 255)
    private String tags;

    /** 审核驳回原因（仅 REJECTED 状态有值） */
    @Column(length = 255)
    private String rejectReason;

    @Column(nullable = false)
    private long downloadCount = 0;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }

    public String getStoredName() { return storedName; }
    public void setStoredName(String storedName) { this.storedName = storedName; }

    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }

    public long getFileSize() { return fileSize; }
    public void setFileSize(long fileSize) { this.fileSize = fileSize; }

    public String getSha256() { return sha256; }
    public void setSha256(String sha256) { this.sha256 = sha256; }

    public FileStatus getStatus() { return status; }
    public void setStatus(FileStatus status) { this.status = status; }

    public User getOwner() { return owner; }
    public void setOwner(User owner) { this.owner = owner; }

    public long getDownloadCount() { return downloadCount; }
    public void setDownloadCount(long downloadCount) { this.downloadCount = downloadCount; }

    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }

    public String getCourse() { return course; }
    public void setCourse(String course) { this.course = course; }

    public String getMaterialType() { return materialType; }
    public void setMaterialType(String materialType) { this.materialType = materialType; }

    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }

    public String getRejectReason() { return rejectReason; }
    public void setRejectReason(String rejectReason) { this.rejectReason = rejectReason; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    /** 是否支持在线预览（PDF / 图片） */
    public boolean isPreviewable() {
        if (contentType == null) {
            return false;
        }
        return contentType.equals("application/pdf") || contentType.startsWith("image/");
    }

    /** 友好显示文件大小（B/KB/MB），供页面直接展示。 */
    public String getFormattedSize() {
        if (fileSize >= 1024 * 1024) {
            return String.format("%.1f MB", fileSize / (1024.0 * 1024));
        }
        if (fileSize >= 1024) {
            return String.format("%.1f KB", fileSize / 1024.0);
        }
        return fileSize + " B";
    }
}
