package com.campus.share.repository;

import com.campus.share.entity.Favorite;
import com.campus.share.entity.FileResource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FavoriteRepository extends JpaRepository<Favorite, Long> {

    Optional<Favorite> findByUserIdAndFileId(Long userId, Long fileId);

    boolean existsByUserIdAndFileId(Long userId, Long fileId);

    long countByFileId(Long fileId);

    List<Favorite> findByUserIdOrderByCreatedAtDesc(Long userId);

    void deleteByFileId(Long fileId);

    /** 我的收藏对应的资料列表（按收藏时间倒序） */
    @Query("select fav.file from Favorite fav where fav.user.id = :uid order by fav.createdAt desc")
    List<FileResource> findFilesOfUser(@Param("uid") Long uid);
}
