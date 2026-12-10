package com.example.demo.Controllers;

import java.security.SecureRandom;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.Service.EmailService;
import com.example.demo.entity.Teacher;
import com.example.demo.enums.TeacherStatus;
import com.example.demo.repository.TeacherRepository;
import com.example.demo.security.LoginRateLimiter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@Controller
public class TeacherOTPController {

	private static final int MAX_ATTEMPTS = 5;
	private static final long OTP_VALIDITY_MS = 5 * 60 * 1000;
	private static final long RESEND_WAIT_MS = 30_000;
	private static final int MAX_SENDS = 5;

	private final SecureRandom random = new SecureRandom();
	private final EmailService mailService;
	private final TeacherRepository teacherRepo;
	private final LoginRateLimiter rateLimiter;

	public TeacherOTPController(EmailService mailService, TeacherRepository teacherRepo, LoginRateLimiter rateLimiter) {
		this.mailService = mailService;
		this.teacherRepo = teacherRepo;
		this.rateLimiter = rateLimiter;
	}

	private String generateOtp() {
		return String.valueOf(100000 + random.nextInt(900000));
	}

	private void clearOtp(HttpSession session) {
		session.removeAttribute("OTP");
		session.removeAttribute("OTP_TIME");
		session.removeAttribute("OTP_LAST_SENT");
		session.removeAttribute("OTP_EMAIL");
		session.removeAttribute("OTP_ATTEMPTS");
		session.removeAttribute("OTP_SENDS");
		session.removeAttribute("OTP_UNKNOWN");
	}

	@GetMapping("/teacher-otp")
	public String otpTeacher(HttpSession session) {
		if (session.getAttribute("OTP_EMAIL") == null) {
			return "redirect:/teacher-auth";
		}
		return "teacher-otp";
	}

	@PostMapping("/teacher-send-otp")
	public String sendOtp(@RequestParam String email, HttpSession session, HttpServletRequest request,
			RedirectAttributes redirectAttributes) {

		// Throttle OTP sends per client so the endpoint can't be used to spam a teacher's
		// inbox or to enumerate which emails are registered.
		String rlKey = "otp-send:" + rateLimiter.clientKey(request);
		long wait = rateLimiter.blockedForSeconds(rlKey);
		if (wait > 0) {
			redirectAttributes.addFlashAttribute("error", LoginRateLimiter.waitMessage(wait));
			return "redirect:/teacher-auth";
		}
		rateLimiter.recordFailure(rlKey);

		Teacher teacher = teacherRepo.findByemail(email.trim());
		if (teacher == null) {
			teacher = teacherRepo.findByemail(email.trim().toLowerCase());
		}
		if (teacher == null) {
			// Answer exactly as for a real account, so this form can't be used to find out
			// which emails are registered. A code is kept in the session but never mailed,
			// so it cannot be entered.
			long now = System.currentTimeMillis();
			session.setAttribute("OTP", generateOtp());
			session.setAttribute("OTP_EMAIL", email.trim().toLowerCase());
			session.setAttribute("OTP_TIME", now);
			session.setAttribute("OTP_LAST_SENT", now);
			session.setAttribute("OTP_ATTEMPTS", 0);
			session.setAttribute("OTP_SENDS", 1);
			session.setAttribute("OTP_UNKNOWN", true);
			redirectAttributes.addFlashAttribute("otpSent", true);
			return "redirect:/teacher-otp";
		}
		session.removeAttribute("OTP_UNKNOWN");
		if (teacher.getStatus() != null && teacher.getStatus() != TeacherStatus.ACTIVE) {
			redirectAttributes.addFlashAttribute("error", "Your account is " + teacher.getStatus().name().toLowerCase()
					+ ". Please contact the admin.");
			return "redirect:/teacher-auth";
		}

		Long lastSent = (Long) session.getAttribute("OTP_LAST_SENT");
		long now = System.currentTimeMillis();
		if (lastSent != null && now - lastSent < RESEND_WAIT_MS && teacher.getEmail().equals(session.getAttribute("OTP_EMAIL"))) {
			redirectAttributes.addFlashAttribute("error", "Please wait before requesting a new OTP.");
			return "redirect:/teacher-otp";
		}

		String otp = generateOtp();

		session.setAttribute("OTP", otp);
		session.setAttribute("OTP_EMAIL", teacher.getEmail());
		session.setAttribute("OTP_TIME", now);
		session.setAttribute("OTP_LAST_SENT", now);
		session.setAttribute("OTP_ATTEMPTS", 0);
		session.setAttribute("OTP_SENDS", 1);

		try {
			mailService.sendOtp(teacher.getEmail(), otp);
		} catch (RuntimeException e) {
			// mail server down / bad credentials: show a message instead of a 500 page
			session.removeAttribute("OTP");
			session.removeAttribute("OTP_LAST_SENT");
			redirectAttributes.addFlashAttribute("error",
					"We couldn't send the OTP email right now. Please try again in a few minutes.");
			return "redirect:/teacher-auth";
		}

		redirectAttributes.addFlashAttribute("otpSent", true);
		return "redirect:/teacher-otp";
	}

	@PostMapping("/teacher-verify-otp")
	public String verifyOtp(@RequestParam String otp, HttpServletRequest request,
			RedirectAttributes redirectAttributes) {

		HttpSession session = request.getSession();
		String sessionOtp = (String) session.getAttribute("OTP");
		Long time = (Long) session.getAttribute("OTP_TIME");
		Integer attempts = (Integer) session.getAttribute("OTP_ATTEMPTS");
		attempts = attempts == null ? 0 : attempts;

		if (sessionOtp == null || time == null || System.currentTimeMillis() - time > OTP_VALIDITY_MS) {
			session.removeAttribute("OTP");
			redirectAttributes.addFlashAttribute("error", "OTP expired. Please request a new one.");
			return "redirect:/teacher-otp";
		}

		if (!sessionOtp.equals(otp == null ? "" : otp.trim())) {
			attempts++;
			session.setAttribute("OTP_ATTEMPTS", attempts);
			if (attempts >= MAX_ATTEMPTS) {
				clearOtp(session);
				redirectAttributes.addFlashAttribute("error", "Too many wrong attempts. Please log in again.");
				return "redirect:/teacher-auth";
			}
			redirectAttributes.addFlashAttribute("error",
					"Invalid OTP (" + (MAX_ATTEMPTS - attempts) + " attempts left)");
			return "redirect:/teacher-otp";
		}

		String email = (String) session.getAttribute("OTP_EMAIL");
		Teacher teacher = teacherRepo.findByemail(email);
		if (teacher == null || Boolean.TRUE.equals(session.getAttribute("OTP_UNKNOWN"))) {
			clearOtp(session);
			redirectAttributes.addFlashAttribute("error", "Invalid OTP. Please log in again.");
			return "redirect:/teacher-auth";
		}

		clearOtp(session);
		request.changeSessionId(); // prevent session fixation
		session.setAttribute("TEACHER_LOGGED_IN", true);
		session.setAttribute("teacherId", teacher.getTeacherId());

		return "redirect:/teacher-dashboard";
	}

	@PostMapping("/teacher-resend-otp")
	public String resendOtp(HttpSession session, RedirectAttributes redirectAttributes) {

		String email = (String) session.getAttribute("OTP_EMAIL");
		Long lastSent = (Long) session.getAttribute("OTP_LAST_SENT");
		Integer sends = (Integer) session.getAttribute("OTP_SENDS");
		sends = sends == null ? 0 : sends;

		if (email == null) {
			redirectAttributes.addFlashAttribute("error", "Session expired. Please login again.");
			return "redirect:/teacher-auth";
		}

		long now = System.currentTimeMillis();

		if (lastSent != null && (now - lastSent) < RESEND_WAIT_MS) {
			redirectAttributes.addFlashAttribute("error", "Please wait before requesting a new OTP.");
			return "redirect:/teacher-otp";
		}
		if (sends >= MAX_SENDS) {
			clearOtp(session);
			redirectAttributes.addFlashAttribute("error", "Too many OTP requests. Please log in again later.");
			return "redirect:/teacher-auth";
		}

		String newOtp = generateOtp();

		session.setAttribute("OTP", newOtp);
		session.setAttribute("OTP_TIME", now);
		session.setAttribute("OTP_LAST_SENT", now);
		session.setAttribute("OTP_ATTEMPTS", 0);
		session.setAttribute("OTP_SENDS", sends + 1);

		if (Boolean.TRUE.equals(session.getAttribute("OTP_UNKNOWN"))) {
			// not a registered teacher: behave the same, but mail nothing
			redirectAttributes.addFlashAttribute("otpResent", true);
			return "redirect:/teacher-otp";
		}

		try {
			mailService.sendOtp(email, newOtp);
		} catch (RuntimeException e) {
			session.removeAttribute("OTP_LAST_SENT");
			redirectAttributes.addFlashAttribute("error",
					"We couldn't send the OTP email right now. Please try again in a few minutes.");
			return "redirect:/teacher-otp";
		}

		redirectAttributes.addFlashAttribute("otpResent", true);
		return "redirect:/teacher-otp";
	}
}
