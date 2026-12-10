package com.example.demo.scheduler;

import java.time.LocalDateTime;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.example.demo.repository.AdminAuditLogRepository;
import com.example.demo.repository.EmailVerificationCodeRepository;
import com.example.demo.repository.PasswordResetCodeRepository;
import com.example.demo.repository.StudentNotificationRepository;

/** Hourly housekeeping: expired one-time codes, audit entries older than a year, notifications older than 6 months. */
@Component
public class PasswordResetCleanup {

	private final PasswordResetCodeRepository resetRepo;
	private final EmailVerificationCodeRepository verifyRepo;
	private final AdminAuditLogRepository auditRepo;
	private final StudentNotificationRepository notificationRepo;

	public PasswordResetCleanup(PasswordResetCodeRepository resetRepo, EmailVerificationCodeRepository verifyRepo,
			AdminAuditLogRepository auditRepo, StudentNotificationRepository notificationRepo) {
		this.resetRepo = resetRepo;
		this.verifyRepo = verifyRepo;
		this.auditRepo = auditRepo;
		this.notificationRepo = notificationRepo;
	}

	@Scheduled(fixedRate = 3_600_000, initialDelay = 300_000)
	public void purgeExpired() {
		LocalDateTime now = LocalDateTime.now();
		resetRepo.deleteExpired(now);
		verifyRepo.deleteExpired(now);
		auditRepo.deleteOlderThan(now.minusYears(1));
		notificationRepo.deleteOlderThan(now.minusDays(180));
	}
}
