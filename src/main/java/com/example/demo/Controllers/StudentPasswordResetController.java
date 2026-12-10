package com.example.demo.Controllers;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.demo.Service.EmailService;
import com.example.demo.Service.PasswordService;
import com.example.demo.entity.PasswordResetCode;
import com.example.demo.entity.Student;
import com.example.demo.repository.PasswordResetCodeRepository;
import com.example.demo.repository.StudentRepository;
import com.example.demo.security.LoginRateLimiter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * Student "forgot password": a 6-digit code is mailed to the account's address
 * and must be entered, with a new password, within 10 minutes.
 *
 * The request page always answers the same way, so it cannot be used to find
 * out which emails are registered.
 */
@Controller
public class StudentPasswordResetController {

	static final String SESSION_EMAIL = "resetEmail";
	static final int CODE_MINUTES = 10;
	static final int MAX_ATTEMPTS = 5;
	static final int MIN_PASSWORD = 6;

	private final StudentRepository studentRepo;
	private final PasswordResetCodeRepository resetRepo;
	private final PasswordService passwordService;
	private final EmailService emailService;
	private final LoginRateLimiter rateLimiter;
	private final SecureRandom random = new SecureRandom();

	public StudentPasswordResetController(StudentRepository studentRepo, PasswordResetCodeRepository resetRepo,
			PasswordService passwordService, EmailService emailService, LoginRateLimiter rateLimiter) {
		this.studentRepo = studentRepo;
		this.resetRepo = resetRepo;
		this.passwordService = passwordService;
		this.emailService = emailService;
		this.rateLimiter = rateLimiter;
	}

	@GetMapping("/student-forgot-password")
	public String forgotPage() {
		return "student-forgot-password";
	}

	@PostMapping("/student-forgot-password")
	public String sendCode(@RequestParam String email, HttpServletRequest request, HttpSession session,
			Model model) {

		// Every request counts, so the form cannot be used to flood an inbox.
		String rlKey = "pwreset-send:" + rateLimiter.clientKey(request);
		long wait = rateLimiter.blockedForSeconds(rlKey);
		if (wait > 0) {
			model.addAttribute("error", LoginRateLimiter.waitMessage(wait));
			return "student-forgot-password";
		}
		rateLimiter.recordFailure(rlKey);

		String normalized = email == null ? "" : email.trim().toLowerCase();
		if (normalized.isEmpty() || !normalized.contains("@")) {
			model.addAttribute("error", "Enter the email you signed up with");
			return "student-forgot-password";
		}

		// Also cap codes per address, so many IPs cannot keep re-rolling one account's code.
		String emailKey = "pwreset-email:" + normalized;
		boolean emailCapped = rateLimiter.blockedForSeconds(emailKey) > 0;
		rateLimiter.recordFailure(emailKey);

		Optional<Student> student = emailCapped ? Optional.empty() : findStudent(normalized);
		student.ifPresent(s -> {
			String code = String.format("%06d", random.nextInt(1_000_000));
			resetRepo.deleteAllForEmail(s.getEmail());
			resetRepo.save(new PasswordResetCode(s.getEmail(), passwordService.hash(code),
					LocalDateTime.now().plusMinutes(CODE_MINUTES)));
			emailService.sendPasswordResetCode(s.getEmail(), s.getFullname(), code);
		});

		session.setAttribute(SESSION_EMAIL, normalized);
		return "redirect:/student-reset-password";
	}

	@GetMapping("/student-reset-password")
	public String resetPage(HttpSession session, Model model) {
		String email = (String) session.getAttribute(SESSION_EMAIL);
		if (email == null) {
			return "redirect:/student-forgot-password";
		}
		model.addAttribute("maskedEmail", mask(email));
		return "student-reset-password";
	}

	@PostMapping("/student-reset-password")
	public String resetPassword(@RequestParam String code, @RequestParam String password,
			@RequestParam String confirmPassword, HttpSession session, Model model) {

		String email = (String) session.getAttribute(SESSION_EMAIL);
		if (email == null) {
			return "redirect:/student-forgot-password";
		}
		model.addAttribute("maskedEmail", mask(email));

		if (password == null || password.length() < MIN_PASSWORD) {
			model.addAttribute("error", "Password must be at least " + MIN_PASSWORD + " characters");
			return "student-reset-password";
		}
		if (!password.equals(confirmPassword)) {
			model.addAttribute("error", "The two passwords do not match");
			return "student-reset-password";
		}

		Optional<Student> studentOpt = findStudent(email);
		Optional<PasswordResetCode> codeOpt = studentOpt
				.flatMap(s -> resetRepo.findTopByEmailOrderByIdDesc(s.getEmail()));

		if (codeOpt.isEmpty() || codeOpt.get().isExpired()) {
			model.addAttribute("error", "This code has expired or is not valid. Request a new one.");
			return "student-reset-password";
		}

		PasswordResetCode stored = codeOpt.get();
		String entered = code == null ? "" : code.trim();
		if (!passwordService.matches(entered, stored.getCodeHash())) {
			stored.incrementAttempts();
			if (stored.getAttempts() >= MAX_ATTEMPTS) {
				resetRepo.deleteAllForEmail(stored.getEmail());
				model.addAttribute("error", "Too many wrong codes. Request a new one.");
			} else {
				resetRepo.save(stored);
				model.addAttribute("error", "Incorrect code. " + (MAX_ATTEMPTS - stored.getAttempts())
						+ " attempt(s) left.");
			}
			return "student-reset-password";
		}

		Student student = studentOpt.get();
		student.setPassword(passwordService.hash(password));
		if (!student.isEmailConfirmed()) {
			student.setEmailVerified(true); // the reset code reached the inbox, so the address is real
		}
		studentRepo.save(student);
		resetRepo.deleteAllForEmail(stored.getEmail());
		session.removeAttribute(SESSION_EMAIL);

		return "redirect:/student-login?reset";
	}

	private Optional<Student> findStudent(String normalizedEmail) {
		Optional<Student> opt = studentRepo.findByEmail(normalizedEmail);
		// accounts created before emails were lower-cased
		return opt.isPresent() ? opt : studentRepo.findFirstByEmailIgnoreCase(normalizedEmail);
	}

	/** r***@gmail.com — enough for the student to recognise, no more. */
	static String mask(String email) {
		int at = email.indexOf('@');
		if (at <= 0) {
			return email;
		}
		return email.charAt(0) + "***" + email.substring(at);
	}
}
