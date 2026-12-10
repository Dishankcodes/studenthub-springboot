package com.example.demo.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.demo.entity.EmailVerificationCode;
import com.example.demo.entity.Student;
import com.example.demo.repository.EmailVerificationCodeRepository;
import com.example.demo.repository.StudentRepository;
import com.example.demo.security.LoginRateLimiter;

/**
 * Confirms that a new student owns the email they signed up with: a 6-digit
 * code is mailed and must be entered before the first sign-in.
 *
 * Can be switched off with EMAIL_VERIFICATION=false (e.g. if mail is not set up),
 * in which case new accounts are created already verified.
 */
@Service
public class EmailVerificationService {

	public static final int CODE_MINUTES = 30;
	public static final int MAX_ATTEMPTS = 5;

	public enum Result {
		VERIFIED, WRONG_CODE, TOO_MANY_TRIES, EXPIRED
	}

	private final boolean enabled;
	private final EmailVerificationCodeRepository codeRepo;
	private final StudentRepository studentRepo;
	private final PasswordService passwordService;
	private final EmailService emailService;
	private final LoginRateLimiter rateLimiter;
	private final SecureRandom random = new SecureRandom();

	public EmailVerificationService(@Value("${app.email-verification.enabled:true}") boolean enabled,
			EmailVerificationCodeRepository codeRepo, StudentRepository studentRepo, PasswordService passwordService,
			EmailService emailService, LoginRateLimiter rateLimiter) {
		this.enabled = enabled;
		this.codeRepo = codeRepo;
		this.studentRepo = studentRepo;
		this.passwordService = passwordService;
		this.emailService = emailService;
		this.rateLimiter = rateLimiter;
	}

	public boolean isEnabled() {
		return enabled;
	}

	/**
	 * Mail a fresh code (replacing any older one). Returns false, without mailing,
	 * when this address already had 5 codes in the last 15 minutes.
	 */
	public boolean sendCode(Student student) {
		String key = "verify-send:" + student.getEmail();
		if (rateLimiter.blockedForSeconds(key) > 0) {
			return false;
		}
		rateLimiter.recordFailure(key);

		String code = String.format("%06d", random.nextInt(1_000_000));
		codeRepo.deleteAllForEmail(student.getEmail());
		codeRepo.save(new EmailVerificationCode(student.getEmail(), passwordService.hash(code),
				LocalDateTime.now().plusMinutes(CODE_MINUTES)));
		emailService.sendVerificationCode(student.getEmail(), student.getFullname(), code);
		return true;
	}

	/** Seconds until another code may be sent to this address (0 = now). */
	public long resendWaitSeconds(String email) {
		return rateLimiter.blockedForSeconds("verify-send:" + email);
	}

	public Result verify(Student student, String enteredCode) {
		Optional<EmailVerificationCode> opt = codeRepo.findTopByEmailOrderByIdDesc(student.getEmail());
		if (opt.isEmpty() || opt.get().isExpired()) {
			return Result.EXPIRED;
		}
		EmailVerificationCode stored = opt.get();
		String entered = enteredCode == null ? "" : enteredCode.trim();
		if (!passwordService.matches(entered, stored.getCodeHash())) {
			stored.incrementAttempts();
			if (stored.getAttempts() >= MAX_ATTEMPTS) {
				codeRepo.deleteAllForEmail(stored.getEmail());
				return Result.TOO_MANY_TRIES;
			}
			codeRepo.save(stored);
			return Result.WRONG_CODE;
		}
		markVerified(student);
		codeRepo.deleteAllForEmail(stored.getEmail());
		return Result.VERIFIED;
	}

	/** Also used by password reset: receiving the reset code proves the address too. */
	public void markVerified(Student student) {
		if (!Boolean.TRUE.equals(student.getEmailVerified())) {
			student.setEmailVerified(true);
			studentRepo.save(student);
		}
	}

	/** Tries left on the current code, for the "x attempts left" message. */
	public int attemptsLeft(String email) {
		return codeRepo.findTopByEmailOrderByIdDesc(email).map(c -> MAX_ATTEMPTS - c.getAttempts())
				.orElse(MAX_ATTEMPTS);
	}
}
