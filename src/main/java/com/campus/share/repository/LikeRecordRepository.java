package com.campus.share.repository;

import com.campus.share.entity.LikeRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LikeRecordRepository extends JpaRepository<LikeRecord, Long> {

    boolean existsByUserIdAndFileId(Long userId, Long fileId);

    long countByFileId(Long fileId);

    LikeRecord findByUserIdAndFileId(Long userId, Long fileId);

    void deleteByFileId(Long fileId);
}
