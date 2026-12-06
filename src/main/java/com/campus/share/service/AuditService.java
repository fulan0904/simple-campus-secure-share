package com.campus.share.service;

import com.campus.share.entity.AuditLog;
import com.campus.share.repository.AuditLogRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 审计日志服务：所有关键安全操作统一留痕。
 */
@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void record(String username, String action, String detail, String ipAddress) {
        AuditLog log = new AuditLog();
        log.setUsername(username == null || username.isBlank() ? "anonymous" : username);
        log.setAction(action);
        log.setDetail(detail);
        log.setIpAddress(ipAddress);
        auditLogRepository.save(log);
    }

    public List<AuditLog> recent() {
        return auditLogRepository.findTop100ByOrderByCreatedAtDesc();
    }
}
