package com.example.demo.Controllers;

import java.util.Optional;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.Service.EmailVerificationService;
import com.example.demo.entity.Student;
import com.example.demo.repository.StudentRepository;
import com.example.demo.security.LoginRateLimiter;

import jakarta.servlet.http.HttpSession;

/**
 * The "check your inbox" step after student sign-up (and after signing in to an
 * account that was never confirmed). The address being confirmed is kept in the
 * session, never taken from the form, so nobody can confirm someone else's email.
 */
@Controller
public class StudentEmailVerificationController {

	static final String SESSION_EMAIL = "verifyEmail";

	private final StudentRepository studentRepo;
	private final EmailVerificationService verification;

	public StudentEmailVerificationController(StudentRepository studentRepo, EmailVerificationService verification) {
		this.studentRepo = studentRepo;
		this.verification = verification;
	}

	@GetMapping("/student-verify-email")
	public String verifyPage(HttpSession session, Model model) {
		String email = (String) session.getAttribute(SESSION_EMAIL);
		if (email == null) {
			return "redirect:/student-login";
		}
		model.addAttribute("maskedEmail", StudentPasswordResetController.mask(email));
		return "student-verify-email";
	}

	@PostMapping("/student-verify-email")
	public String verify(@RequestParam String code, HttpSession session, Model model) {
		String email = (String) session.getAttribute(SESSION_EMAIL);
		if (email == null) {
			return "redirect:/student-login";
		}
		Optional<Student> opt = studentRepo.findByEmail(email);
		if (opt.isEmpty() || opt.get().isEmailConfirmed()) {
			session.removeAttribute(SESSION_EMAIL);
			return "redirect:/student-login?verified";
		}

		model.addAttribute("maskedEmail", StudentPasswordResetController.mask(email));
		switch (verification.verify(opt.get(), code)) {
		case VERIFIED:
			session.removeAttribute(SESSION_EMAIL);
			return "redirect:/student-login?verified";
		case WRONG_CODE:
			model.addAttribute("error", "Incorrect code. " + verification.attemptsLeft(email) + " attempt(s) left.");
			break;
		case TOO_MANY_TRIES:
			model.addAttribute("error", "Too many wrong codes. Send a new code and try again.");
			break;
		default:
			model.addAttribute("error", "This code has expired. Send a new code.");
		}
		return "student-verify-email";
	}

	@PostMapping("/student-verify-email/resend")
	public String resend(HttpSession session, RedirectAttributes ra) {
		String email = (String) session.getAttribute(SESSION_EMAIL);
		if (email == null) {
			return "redirect:/student-login";
		}
		Optional<Student> opt = studentRepo.findByEmail(email);
		if (opt.isEmpty() || opt.get().isEmailConfirmed()) {
			session.removeAttribute(SESSION_EMAIL);
			return "redirect:/student-login?verified";
		}
		if (verification.sendCode(opt.get())) {
			ra.addFlashAttribute("info", "A new code is on its way.");
		} else {
			ra.addFlashAttribute("error",
					LoginRateLimiter.waitMessage(verification.resendWaitSeconds(email)));
		}
		return "redirect:/student-verify-email";
	}
}
