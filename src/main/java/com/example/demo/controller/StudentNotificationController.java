package com.example.demo.controller;

import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.demo.entity.StudentNotification;
import com.example.demo.repository.StudentNotificationRepository;
import com.example.demo.util.Pager;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/** The student's in-app notification list (application updates, test results, certificates). */
@Controller
public class StudentNotificationController {

	private final StudentNotificationRepository repo;

	public StudentNotificationController(StudentNotificationRepository repo) {
		this.repo = repo;
	}

	@GetMapping("/student-notifications")
	public String list(HttpSession session, HttpServletRequest request, Model model,
			@RequestParam(required = false) Integer page) {
		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null) {
			return "redirect:/student-login";
		}
		Page<StudentNotification> items = repo.findByStudentId(studentId,
				PageRequest.of(Pager.safePage(page), Pager.DEFAULT_SIZE, Sort.by(Sort.Direction.DESC, "id")));
		Pager pager = Pager.of(items, request);
		if (pager.isPastEnd()) {
			return "redirect:" + pager.getLastUrl();
		}
		model.addAttribute("notifications", items.getContent());
		model.addAttribute("pager", pager);
		return "student-notifications";
	}

	/** Mark one as read, then go to the page it points at (or back to the list). */
	@PostMapping("/student-notifications/{id}/open")
	@Transactional
	public String open(@PathVariable Long id, HttpSession session) {
		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null) {
			return "redirect:/student-login";
		}
		StudentNotification n = repo.findByIdAndStudentId(id, studentId).orElse(null);
		if (n == null) {
			return "redirect:/student-notifications";
		}
		n.markRead();
		return "redirect:" + (n.getLink() != null ? n.getLink() : "/student-notifications");
	}

	@PostMapping("/student-notifications/read-all")
	public String readAll(HttpSession session) {
		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null) {
			return "redirect:/student-login";
		}
		repo.markAllRead(studentId, LocalDateTime.now());
		return "redirect:/student-notifications";
	}
}
