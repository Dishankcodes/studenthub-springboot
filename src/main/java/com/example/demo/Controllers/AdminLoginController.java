package com.example.demo.Controllers;

import java.util.Optional;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.demo.Service.PasswordService;
import com.example.demo.security.LoginRateLimiter;
import com.example.demo.entity.Admin;
import com.example.demo.repository.AdminRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@Controller
public class AdminLoginController {

	private final AdminRepository adminrepo;
	private final PasswordService passwordService;
	private final LoginRateLimiter rateLimiter;

	public AdminLoginController(AdminRepository adminrepo, PasswordService passwordService,
			LoginRateLimiter rateLimiter) {
		this.adminrepo = adminrepo;
		this.passwordService = passwordService;
		this.rateLimiter = rateLimiter;
	}

	@GetMapping("/admin-login")
	public String admin_login(Model model) {
		model.addAttribute("admin", new Admin());
		return "admin-login";
	}

	@PostMapping("/admin-dashboard")
	public String loginAdmin(@RequestParam String email, @RequestParam(required = false) String username,
			@RequestParam String password, HttpServletRequest request, Model model) {

		String rlKey = rateLimiter.clientKey(request);
		long wait = rateLimiter.blockedForSeconds(rlKey);
		if (wait > 0) {
			Admin form = new Admin();
			form.setEmail(email);
			form.setUsername(username);
			model.addAttribute("admin", form);
			model.addAttribute("error", LoginRateLimiter.waitMessage(wait));
			return "admin-login";
		}

		Optional<Admin> opt = adminrepo.findByEmail(email);

		if (opt.isEmpty() || username == null || !username.equals(opt.get().getUsername())
				|| !passwordService.matches(password, opt.get().getPassword())) {

			rateLimiter.recordFailure(rlKey);
			Admin form = new Admin();
			form.setEmail(email);
			form.setUsername(username);
			model.addAttribute("admin", form);
			model.addAttribute("error", "Admin not found or Invalid Password ");
			return "admin-login";
		}

		rateLimiter.reset(rlKey);

		Admin admin = opt.get();
		// BCrypt hash for accounts still stored in plain text
		if (passwordService.needsUpgrade(admin.getPassword())) {
			admin.setPassword(passwordService.hash(password));
			adminrepo.save(admin);
		}

		HttpSession session = request.getSession(true);
		request.changeSessionId(); // prevent session fixation
		session.setAttribute("adminEmail", admin.getEmail());
		session.setAttribute("adminUsername", admin.getUsername());

		return "redirect:/admin-dashboard";
	}

}
