package com.campus.share.repository;

import com.campus.share.entity.Rating;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RatingRepository extends JpaRepository<Rating, Long> {

    Rating findByUserIdAndFileId(Long userId, Long fileId);

    long countByFileId(Long fileId);

    void deleteByFileId(Long fileId);

    /** 平均评分，无评分时返回 null */
    @Query("select avg(r.score) from Rating r where r.file.id = :fid")
    Double avgScoreByFileId(@Param("fid") Long fid);
}
