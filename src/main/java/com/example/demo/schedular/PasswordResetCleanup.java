package com.example.demo.schedular;

import java.time.LocalDateTime;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.example.demo.repository.PasswordResetCodeRepository;

/** Removes expired password-reset codes once an hour. */
@Component
public class PasswordResetCleanup {

	private final PasswordResetCodeRepository resetRepo;

	public PasswordResetCleanup(PasswordResetCodeRepository resetRepo) {
		this.resetRepo = resetRepo;
	}

	@Scheduled(fixedRate = 3_600_000, initialDelay = 300_000)
	public void purgeExpired() {
		resetRepo.deleteExpired(LocalDateTime.now());
	}
}
