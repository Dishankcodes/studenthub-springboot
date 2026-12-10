package com.example.demo.schedular;

import java.time.LocalDateTime;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.example.demo.repository.AdminAuditLogRepository;
import com.example.demo.repository.EmailVerificationCodeRepository;
import com.example.demo.repository.PasswordResetCodeRepository;

/** Hourly housekeeping: expired one-time codes, and audit entries older than a year. */
@Component
public class PasswordResetCleanup {

	private final PasswordResetCodeRepository resetRepo;
	private final EmailVerificationCodeRepository verifyRepo;
	private final AdminAuditLogRepository auditRepo;

	public PasswordResetCleanup(PasswordResetCodeRepository resetRepo, EmailVerificationCodeRepository verifyRepo,
			AdminAuditLogRepository auditRepo) {
		this.resetRepo = resetRepo;
		this.verifyRepo = verifyRepo;
		this.auditRepo = auditRepo;
	}

	@Scheduled(fixedRate = 3_600_000, initialDelay = 300_000)
	public void purgeExpired() {
		LocalDateTime now = LocalDateTime.now();
		resetRepo.deleteExpired(now);
		verifyRepo.deleteExpired(now);
		auditRepo.deleteOlderThan(now.minusYears(1));
	}
}
