package com.campus.share.repository;

import com.campus.share.entity.FileResource;
import com.campus.share.entity.FileStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface FileResourceRepository extends JpaRepository<FileResource, Long> {

    /**
     * 关键字检索（参数化查询，杜绝 SQL 注入）。
     */
    @Query("select f from FileResource f where lower(f.title) like lower(concat('%', :kw, '%')) order by f.createdAt desc")
    List<FileResource> searchByTitle(@Param("kw") String kw);

    List<FileResource> findAllByOrderByCreatedAtDesc();

    List<FileResource> findByStatusOrderByCreatedAtDesc(FileStatus status);

    List<FileResource> findByOwnerIdOrderByCreatedAtDesc(Long ownerId);

    long countByStatus(FileStatus status);

    /** 按状态分页（首页资料列表）。 */
    Page<FileResource> findByStatus(FileStatus status, Pageable pageable);

    /**
     * 首页浏览/检索：支持标题、标签、简介模糊搜索 + 学科/课程/资料类型过滤。
     */
    @Query("""
            select f from FileResource f
            where f.status = :status
              and (:kw is null
                   or lower(f.title) like lower(concat('%', :kw, '%'))
                   or lower(f.tags) like lower(concat('%', :kw, '%'))
                   or lower(f.description) like lower(concat('%', :kw, '%')))
              and (:subject is null or f.subject = :subject)
              and (:course is null or f.course = :course)
              and (:type is null or f.materialType = :type)
            """)
    Page<FileResource> browse(@Param("status") FileStatus status,
                              @Param("kw") String kw,
                              @Param("subject") String subject,
                              @Param("course") String course,
                              @Param("type") String type,
                              Pageable pageable);

    /** 平台总下载量（资料下载次数合计）。 */
    @Query("select coalesce(sum(f.downloadCount), 0) from FileResource f")
    long sumDownloadCount();
}
