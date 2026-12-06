package com.campus.share.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * 评分记录：用户对资料打 1-5 分，每人对同一资料一条（可修改覆盖）。
 */
@Entity
@Table(name = "rating",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "file_id"}))
public class Rating {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "file_id", nullable = false)
    private FileResource file;

    /** 1-5 分 */
    @Column(nullable = false)
    private int score;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public FileResource getFile() { return file; }
    public void setFile(FileResource file) { this.file = file; }

    public int getScore() { return score; }
    public void setScore(int score) { this.score = score; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
