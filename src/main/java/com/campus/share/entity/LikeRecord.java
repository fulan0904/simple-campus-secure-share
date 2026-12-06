package com.campus.share.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * 点赞记录：用户对资料点赞（每人每资料一条）。
 */
@Entity
@Table(name = "like_record",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "file_id"}))
public class LikeRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "file_id", nullable = false)
    private FileResource file;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public FileResource getFile() { return file; }
    public void setFile(FileResource file) { this.file = file; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
