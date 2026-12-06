package com.campus.share.service;

import com.campus.share.entity.Comment;
import com.campus.share.entity.DownloadRecord;
import com.campus.share.entity.Favorite;
import com.campus.share.entity.FileResource;
import com.campus.share.entity.LikeRecord;
import com.campus.share.entity.Rating;
import com.campus.share.entity.Role;
import com.campus.share.entity.User;
import com.campus.share.repository.CommentRepository;
import com.campus.share.repository.DownloadRecordRepository;
import com.campus.share.repository.FavoriteRepository;
import com.campus.share.repository.LikeRecordRepository;
import com.campus.share.repository.RatingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 互动服务：收藏、点赞、评分、评论。
 */
@Service
public class InteractionService {

    private final FavoriteRepository favoriteRepository;
    private final LikeRecordRepository likeRepository;
    private final CommentRepository commentRepository;
    private final RatingRepository ratingRepository;
    private final DownloadRecordRepository downloadRecordRepository;

    public InteractionService(FavoriteRepository favoriteRepository,
                              LikeRecordRepository likeRepository,
                              CommentRepository commentRepository,
                              RatingRepository ratingRepository,
                              DownloadRecordRepository downloadRecordRepository) {
        this.favoriteRepository = favoriteRepository;
        this.likeRepository = likeRepository;
        this.commentRepository = commentRepository;
        this.ratingRepository = ratingRepository;
        this.downloadRecordRepository = downloadRecordRepository;
    }

    // ---------- 收藏 ----------

    /** 收藏/取消收藏（切换）。返回 true 表示收藏，false 表示取消。 */
    public boolean toggleFavorite(User user, FileResource file) {
        return favoriteRepository.findByUserIdAndFileId(user.getId(), file.getId())
                .map(fav -> {
                    favoriteRepository.delete(fav);
                    return false;
                })
                .orElseGet(() -> {
                    Favorite fav = new Favorite();
                    fav.setUser(user);
                    fav.setFile(file);
                    favoriteRepository.save(fav);
                    return true;
                });
    }

    public boolean hasFavorited(Long userId, Long fileId) {
        return favoriteRepository.existsByUserIdAndFileId(userId, fileId);
    }

    public long favoriteCount(Long fileId) {
        return favoriteRepository.countByFileId(fileId);
    }

    public List<Favorite> favoritesOf(Long userId) {
        return favoriteRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    // ---------- 点赞 ----------

    /** 点赞/取消点赞（切换）。返回 true 表示点赞，false 表示取消。 */
    public boolean toggleLike(User user, FileResource file) {
        LikeRecord existing = likeRepository.findByUserIdAndFileId(user.getId(), file.getId());
        if (existing != null) {
            likeRepository.delete(existing);
            return false;
        }
        LikeRecord like = new LikeRecord();
        like.setUser(user);
        like.setFile(file);
        likeRepository.save(like);
        return true;
    }

    public boolean hasLiked(Long userId, Long fileId) {
        return likeRepository.existsByUserIdAndFileId(userId, fileId);
    }

    public long likeCount(Long fileId) {
        return likeRepository.countByFileId(fileId);
    }

    // ---------- 评分 ----------

    /** 打分（1-5），重复评分覆盖旧值。 */
    public void rate(User user, FileResource file, Integer score) {
        if (score == null || score < 1 || score > 5) {
            throw new IllegalArgumentException("评分需在 1-5 分之间");
        }
        Rating rating = ratingRepository.findByUserIdAndFileId(user.getId(), file.getId());
        if (rating == null) {
            rating = new Rating();
            rating.setUser(user);
            rating.setFile(file);
        }
        rating.setScore(score);
        ratingRepository.save(rating);
    }

    public Double avgRating(Long fileId) {
        return ratingRepository.avgScoreByFileId(fileId);
    }

    public long ratingCount(Long fileId) {
        return ratingRepository.countByFileId(fileId);
    }

    public Integer myScore(Long userId, Long fileId) {
        Rating r = ratingRepository.findByUserIdAndFileId(userId, fileId);
        return r == null ? null : r.getScore();
    }

    // ---------- 评论 ----------

    public Comment addComment(User user, FileResource file, String content, Long parentId) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("评论内容不能为空");
        }
        String text = content.trim();
        if (text.length() > 500) {
            throw new IllegalArgumentException("评论最多 500 字");
        }
        Comment comment = new Comment();
        comment.setUser(user);
        comment.setFile(file);
        comment.setContent(text);
        if (parentId != null) {
            Comment parent = commentRepository.findById(parentId)
                    .orElseThrow(() -> new IllegalArgumentException("回复的评论不存在"));
            if (!parent.getFile().getId().equals(file.getId())) {
                throw new IllegalArgumentException("回复的评论不属于当前资料");
            }
            comment.setParent(parent);
        }
        return commentRepository.save(comment);
    }

    /** 删除评论：作者或管理员可删；其下的回复一并删除。 */
    @Transactional
    public void deleteComment(User user, Long commentId) {
        Comment c = commentRepository.findById(commentId)
                .orElseThrow(() -> new IllegalArgumentException("评论不存在"));
        boolean isAdmin = user.getRole() == Role.ROLE_ADMIN;
        if (!isAdmin && !c.getUser().getId().equals(user.getId())) {
            throw new IllegalArgumentException("无权删除该评论");
        }
        commentRepository.deleteAll(commentRepository.findByParentIdOrderByIdAsc(commentId));
        commentRepository.delete(c);
    }

    public List<Comment> comments(Long fileId) {
        return commentRepository.findByFileIdOrderByCreatedAtAsc(fileId);
    }

    public long commentCount(Long fileId) {
        return commentRepository.countByFileId(fileId);
    }

    // ---------- 下载历史 ----------

    public void recordDownload(User user, FileResource file) {
        DownloadRecord record = new DownloadRecord();
        record.setUser(user);
        record.setFile(file);
        downloadRecordRepository.save(record);
    }

    public List<DownloadRecord> historyOf(Long userId) {
        return downloadRecordRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    // ---------- 资料删除时清理关联记录 ----------

    /** 删除资料时清理其全部收藏、点赞、评论、评分、下载记录，避免悬挂引用。 */
    @Transactional
    public void deleteAllForFile(Long fileId) {
        favoriteRepository.deleteByFileId(fileId);
        likeRepository.deleteByFileId(fileId);
        ratingRepository.deleteByFileId(fileId);
        commentRepository.deleteByFileId(fileId);
        downloadRecordRepository.deleteByFileId(fileId);
    }

    // ---------- 全局统计 ----------

    public long totalFavorites() {
        return favoriteRepository.count();
    }

    public long totalLikes() {
        return likeRepository.count();
    }

    public long totalComments() {
        return commentRepository.count();
    }

    public long totalRatings() {
        return ratingRepository.count();
    }
}
