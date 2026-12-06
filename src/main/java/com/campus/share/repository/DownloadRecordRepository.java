package com.campus.share.repository;

import com.campus.share.entity.DownloadRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DownloadRecordRepository extends JpaRepository<DownloadRecord, Long> {

    List<DownloadRecord> findByUserIdOrderByCreatedAtDesc(Long userId);

    void deleteByFileId(Long fileId);
}
