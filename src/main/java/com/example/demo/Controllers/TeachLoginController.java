package com.example.demo.Controllers;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import com.example.demo.Service.PasswordService;
import com.example.demo.entity.Teacher;
import com.example.demo.enums.TeacherStatus;
import com.example.demo.repository.TeacherRepository;

@Controller
public class TeachLoginController {

	private final TeacherRepository teacherRepo;
	private final PasswordService passwordService;

	public TeachLoginController(TeacherRepository teacherRepo, PasswordService passwordService) {
		this.teacherRepo = teacherRepo;
		this.passwordService = passwordService;
	}

	@GetMapping("/teacher-register")
	public String teacher_register(Model model) {
		model.addAttribute("teacher", new Teacher());
		return "teacher-register";
	}

	@GetMapping("/teacher-auth")
	public String teacher_login() {
		return "teacher-auth";
	}

	@PostMapping("/teacher-auth")
	public String registerTeacher(@ModelAttribute("teacher") Teacher form, Model model) {

		String email = form.getEmail() == null ? "" : form.getEmail().trim().toLowerCase();

		if (email.isEmpty()) {
			model.addAttribute("error", "Email is required");
			return "teacher-register";
		}

		if (teacherRepo.existsByEmail(email)) {
			model.addAttribute("error", "Email Already Registered !");
			return "teacher-register";
		}

		if (teacherRepo.existsByPhoneno(form.getPhoneno())) {
			model.addAttribute("error", "Phone number already registered!");
			return "teacher-register";
		}

		// Copy only visitor-editable fields (never id or status from the request)
		Teacher teacher = new Teacher();
		teacher.setFirstname(form.getFirstname());
		teacher.setLastname(form.getLastname());
		teacher.setPhoneno(form.getPhoneno());
		teacher.setCountryCode(form.getCountryCode());
		teacher.setEmail(email);
		if (form.getPassword() != null && !form.getPassword().isBlank()) {
			teacher.setPassword(passwordService.hash(form.getPassword()));
		}
		teacher.setStatus(TeacherStatus.ACTIVE);

		teacherRepo.save(teacher);
		return "redirect:/teacher-auth?registered";
	}

	/** Old email-only "login" (no password, no OTP). Teachers now log in via OTP only. */
	@PostMapping("/teacher-dashboard")
	public String loginTeacher() {
		return "redirect:/teacher-auth";
	}

}
