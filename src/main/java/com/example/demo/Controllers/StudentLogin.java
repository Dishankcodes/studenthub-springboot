package com.example.demo.Controllers;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.demo.Service.EmailVerificationService;
import com.example.demo.Service.PasswordService;
import com.example.demo.entity.Student;
import com.example.demo.repository.StudentRepository;
import com.example.demo.security.LoginRateLimiter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@Controller
public class StudentLogin {

	private final StudentRepository repo;
	private final PasswordService passwordService;
	private final LoginRateLimiter rateLimiter;
	private final EmailVerificationService verification;

	public StudentLogin(StudentRepository repo, PasswordService passwordService, LoginRateLimiter rateLimiter,
			EmailVerificationService verification) {
		this.repo = repo;
		this.passwordService = passwordService;
		this.rateLimiter = rateLimiter;
		this.verification = verification;
	}

	@GetMapping("/student-login")
	public String student_login(Model model, @RequestParam(required = false) String success) {

		model.addAttribute("student", new Student());

		if (success != null) {
			model.addAttribute("success", "Registration successful");
		}
		return "student-login";
	}

	@PostMapping("/student-login")
	public String registerStudent(@ModelAttribute("student") Student form, Model model, HttpSession session) {

		String email = form.getEmail() == null ? "" : form.getEmail().trim().toLowerCase();

		if (email.isEmpty() || form.getPassword() == null || form.getPassword().length() < 6) {
			model.addAttribute("signupError", "Enter a valid email and a password of at least 6 characters");
			form.setPassword(null);
			return "student-login";
		}

		if (repo.existsByEmail(email)) {
			model.addAttribute("signupError", "Email already registered");
			form.setPassword(null);
			return "student-login";
		}

		// Copy only the fields a visitor may set. Binding straight into the entity
		// would let a request send "studid=5" and overwrite another account.
		Student student = new Student();
		student.setFullname(form.getFullname());
		student.setCollege(form.getCollege());
		student.setDegree(form.getDegree());
		student.setInterests(form.getInterests() == null ? "" : form.getInterests());
		student.setEmail(email);
		student.setPassword(passwordService.hash(form.getPassword()));
		student.setJoinedOn(LocalDate.now());

		if (!verification.isEnabled()) {
			student.setEmailVerified(true);
			repo.save(student);
			return "redirect:/student-login?success";
		}

		student.setEmailVerified(false);
		repo.save(student);
		verification.sendCode(student);
		session.setAttribute(StudentEmailVerificationController.SESSION_EMAIL, student.getEmail());
		return "redirect:/student-verify-email";
	}

	// ================== LOGIN ==================
	@PostMapping("/student-dashboard")
	public String loginStudent(@RequestParam String email, @RequestParam String password, Model model,
			HttpServletRequest request) {

		String rlKey = rateLimiter.clientKey(request);
		long wait = rateLimiter.blockedForSeconds(rlKey);
		if (wait > 0) {
			model.addAttribute("loginError", LoginRateLimiter.waitMessage(wait));
			model.addAttribute("student", new Student());
			return "student-login";
		}

		Optional<Student> opt = repo.findByEmail(email.trim().toLowerCase());
		if (opt.isEmpty()) {
			opt = repo.findByEmail(email.trim()); // accounts created before emails were lower-cased
		}

		if (opt.isEmpty() || !passwordService.matches(password, opt.get().getPassword())) {
			rateLimiter.recordFailure(rlKey);
			model.addAttribute("loginError", "Invalid email or password");
			model.addAttribute("student", new Student());
			return "student-login";
		}

		rateLimiter.reset(rlKey);

		Student student = opt.get();
		if (passwordService.needsUpgrade(student.getPassword())) {
			student.setPassword(passwordService.hash(password));
			repo.save(student);
		}

		// Right password, but the sign-up email was never confirmed: send a code first.
		if (verification.isEnabled() && !student.isEmailConfirmed()) {
			verification.sendCode(student); // quietly skipped if this address hit the send limit
			request.getSession(true).setAttribute(StudentEmailVerificationController.SESSION_EMAIL,
					student.getEmail());
			return "redirect:/student-verify-email?pending";
		}

		HttpSession session = request.getSession(true);
		request.changeSessionId(); // prevent session fixation
		session.setAttribute("studentId", student.getStudid());
		session.setAttribute("studentEmail", student.getEmail());

		return "redirect:/student-dashboard";
	}

	@GetMapping("/student-logout")
	public String logout(HttpSession session) {
		session.invalidate();
		return "redirect:/student-login";
	}

}
