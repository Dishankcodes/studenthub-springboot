package com.example.demo.Controllers;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.demo.entity.AdminAuditLog;
import com.example.demo.repository.AdminAuditLogRepository;
import com.example.demo.util.Pager;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/** Read-only page listing admin changes and sign-ins (see AdminAuditInterceptor). */
@Controller
public class AdminAuditLogController {

	private final AdminAuditLogRepository repo;

	public AdminAuditLogController(AdminAuditLogRepository repo) {
		this.repo = repo;
	}

	@GetMapping("/admin-audit-log")
	public String auditLog(HttpSession session, Model model, HttpServletRequest request,
			@RequestParam(required = false) Integer page, @RequestParam(defaultValue = "") String q) {

		Page<AdminAuditLog> entries = repo.search(q.trim().toLowerCase(),
				PageRequest.of(Pager.safePage(page), 50));
		Pager pager = Pager.of(entries, request);
		if (pager.isPastEnd()) {
			return "redirect:" + pager.getLastUrl();
		}
		model.addAttribute("entries", entries.getContent());
		model.addAttribute("pager", pager);
		model.addAttribute("q", q.trim());
		model.addAttribute("username", session.getAttribute("adminUsername"));
		return "admin-audit-log";
	}
}
