package com.example.demo.Controllers;

import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.demo.Service.FileStorageService;
import com.example.demo.entity.ChatUser;
import com.example.demo.entity.InternshipApplication;
import com.example.demo.entity.InternshipCertificate;
import com.example.demo.entity.Internships;
import com.example.demo.enums.ApplicationStatus;
import com.example.demo.enums.ConnectionStatus;
import com.example.demo.enums.UserType;
import com.example.demo.repository.ApplicationRepository;
import com.example.demo.repository.ChatUserRepository;
import com.example.demo.repository.ConnectionRepository;
import com.example.demo.repository.InternshipCertificateRepository;
import com.example.demo.repository.InternshipRepository;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@Controller
public class StudentOtherController {

	@Autowired
	private ApplicationRepository applicationRepo;

	@Autowired
	private InternshipCertificateRepository internshipCertRepo;

	@Autowired
	private InternshipRepository internshipRepo;

	@Autowired
	private FileStorageService storage;

	
	
	
	@GetMapping("/student/next-step")
	public String nextStep(@RequestParam(required = false) Integer internshipId, Model model, HttpSession session) {

		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null) {
			return "redirect:/student-login";
		}
		if (internshipId == null) {
			return "redirect:/student-internships";
		}

		Internships internship = internshipRepo.findById(internshipId).orElse(null);

		InternshipApplication app = applicationRepo.findByStudent_StudidAndInternship_Id(studentId, internshipId)
				.orElse(null);

		if (internship == null || app == null) {
			return "redirect:/student-internships";
		}

		model.addAttribute("internship", internship);
		model.addAttribute("app", app);

		return "student-next-step";
	}

	@PostMapping("/student/reapply")
	public String reapply(@RequestParam(required = false) Integer internshipId, HttpSession session) {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null) {
			return "redirect:/student-login";
		}
		if (internshipId == null) {
			return "redirect:/student-internships";
		}

		InternshipApplication app = applicationRepo.findByStudent_StudidAndInternship_Id(studentId, internshipId)
				.orElse(null);

		// only a rejected application can be re-submitted
		if (app != null && app.getStatus() == ApplicationStatus.REJECTED) {
			app.setStatus(ApplicationStatus.APPLIED);
			app.setAllowReattempt(false);
			applicationRepo.save(app);
		}

		return "redirect:/student-internship-detail?id=" + internshipId;
	}

	@GetMapping("/student-internship/certificate/{internshipId}")
	public void downloadInternshipCertificate(@PathVariable Integer internshipId, HttpSession session,
			HttpServletResponse response) throws Exception {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null) {
			response.sendRedirect("/student-login");
			return;
		}

		InternshipCertificate cert = internshipCertRepo.findByStudentStudidAndInternshipId(studentId, internshipId)
				.orElse(null);

		if (cert == null) {
			response.sendError(404, "Certificate not found");
			return;
		}
		String url = cert.getPdfPath();
		if (url != null && !url.startsWith("/")) {
			url = "/" + url; // legacy records stored "uploads/..."
		}
		Path file = storage.toPath(url);
		if (file == null || !Files.isRegularFile(file)) {
			response.sendError(404, "Certificate file not found");
			return;
		}

		String studentName = safeName(cert.getStudent() != null ? cert.getStudent().getFullname() : null, "Student");
		String internshipName = safeName(cert.getInternship() != null ? cert.getInternship().getTitle() : null,
				"Internship");

		String fileName = studentName + "-" + internshipName + "-Certificate.pdf";

		response.setContentType("application/pdf");
		response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
		Files.copy(file, response.getOutputStream());
		response.getOutputStream().flush();
	}

	private static String safeName(String value, String fallback) {
		if (value == null) {
			return fallback;
		}
		String v = value.replaceAll("[^a-zA-Z0-9 ]", "").trim().replace(" ", "_");
		return v.isEmpty() ? fallback : v;
	}
}
