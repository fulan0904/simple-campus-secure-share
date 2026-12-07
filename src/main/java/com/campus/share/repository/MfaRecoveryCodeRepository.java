package com.campus.share.repository;

import com.campus.share.entity.MfaRecoveryCode;
import com.campus.share.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MfaRecoveryCodeRepository extends JpaRepository<MfaRecoveryCode, Long> {

    List<MfaRecoveryCode> findByUserAndUsedFalseOrderByIdAsc(User user);

    List<MfaRecoveryCode> findByUser(User user);

    long countByUserAndUsedFalse(User user);
}
