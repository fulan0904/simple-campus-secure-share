package com.campus.share.repository;

import com.campus.share.entity.Comment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CommentRepository extends JpaRepository<Comment, Long> {

    List<Comment> findByFileIdOrderByCreatedAtAsc(Long fileId);

    List<Comment> findByParentIdOrderByIdAsc(Long parentId);

    long countByFileId(Long fileId);

    void deleteByFileId(Long fileId);
}
