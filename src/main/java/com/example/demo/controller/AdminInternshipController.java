package com.example.demo.controller;

import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.service.EmailService;
import com.example.demo.entity.Admin;
import com.example.demo.entity.Course;
import com.example.demo.entity.InternshipApplication;
import com.example.demo.entity.InternshipTest;
import com.example.demo.entity.Internships;
import com.example.demo.enums.ApplicationStatus;
import com.example.demo.enums.CourseStatus;
import com.example.demo.repository.AdminRepository;
import com.example.demo.repository.ApplicationRepository;
import com.example.demo.repository.CourseRepository;
import com.example.demo.repository.InternshipRepository;
import com.example.demo.repository.InternshipTestRepository;

import com.example.demo.util.Pager;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@Controller
public class AdminInternshipController {

	private static final Logger log = LoggerFactory.getLogger(AdminInternshipController.class);

	@Autowired
	private com.example.demo.service.NotificationService notificationService;

	@Autowired
	private InternshipRepository internshipRepo;

	@Autowired
	private CourseRepository courseRepo;

	@Autowired
	private AdminRepository adminRepo;

	@Autowired
	private ApplicationRepository applicationRepo;


	@Autowired
	private EmailService emailService;

	@Autowired
	private InternshipTestRepository testRepo;

	@GetMapping("/manage-internships")
	public String manageInternships(Model model, HttpSession session, HttpServletRequest request,
			@RequestParam(required = false) Integer page, @RequestParam(defaultValue = "") String keyword,
			@RequestParam(defaultValue = "") String location) {

		if (session.getAttribute("adminEmail") == null) {
			return "redirect:/admin-login";
		}

		Page<Internships> internships = internshipRepo.searchForAdmin(keyword.trim().toLowerCase(),
				location.trim().toLowerCase(),
				PageRequest.of(Pager.safePage(page), Pager.DEFAULT_SIZE, Sort.by(Sort.Direction.DESC, "id")));
		Pager pager = Pager.of(internships, request);
		if (pager.isPastEnd()) {
			return "redirect:" + pager.getLastUrl();
		}

		model.addAttribute("username", session.getAttribute("adminUsername"));
		model.addAttribute("internships", internships.getContent());
		model.addAttribute("pager", pager);
		model.addAttribute("keyword", keyword.trim());
		model.addAttribute("location", location.trim());
		model.addAttribute("filtered", !keyword.isBlank() || !location.isBlank());

		return "manage-internships";
	}

	@GetMapping("/admin-post-internships")
	public String postInternshipPage(Model model) {

		List<Course> courses = courseRepo.findByStatus(CourseStatus.PUBLISHED);
		model.addAttribute("courses", courses);

		return "admin-post-internships";
	}

	@PostMapping("/admin/internship/save")
	public String saveInternship(@RequestParam String title, @RequestParam String role, @RequestParam String type,
			@RequestParam String location, @RequestParam String skills, @RequestParam(required = false) Integer stipend,
			@RequestParam String duration, @RequestParam(required = false) String startDate,
			@RequestParam String description, @RequestParam(required = false) Integer courseId,
			@RequestParam(required = false) String responsibilities,
			@RequestParam Boolean hasTest, HttpSession session) {

		String adminEmail = (String) session.getAttribute("adminEmail");
		Admin admin = adminEmail != null ? adminRepo.findByEmail(adminEmail).orElse(null) : null;

		Internships i = new Internships();

		i.setTitle(title);
		i.setRole(role);
		i.setType(type);
		i.setLocation(location);
		i.setSkills(skills);
		i.setStipend(stipend);
		i.setDuration(duration);
		i.setHasTest(hasTest);
		if (startDate != null && !startDate.isEmpty()) {
			i.setStartDate(LocalDate.parse(startDate));
		}
		i.setResponsibilities(responsibilities);
		i.setDescription(description);
		i.setAdmin(admin);

		if (courseId != null) {
			Course course = courseRepo.findById(courseId).orElse(null);
			i.setRequiredCourse(course);
		}

		internshipRepo.save(i);

		return "redirect:/manage-internships";
	}

	@GetMapping("/admin-applicants")
	public String viewApplicants(@RequestParam Integer id, Model model, HttpServletRequest request,
			HttpSession session, @RequestParam(required = false) Integer page,
			@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String status) {

		model.addAttribute("username", session.getAttribute("adminUsername"));

		Internships internship = internshipRepo.findById(id).orElse(null);

		if (internship == null) {
			model.addAttribute("internship", null);
			model.addAttribute("applications", List.of());
			model.addAttribute("error", "No internship found or student hasn't applied.");
			return "manage-applicants";
		}

		ApplicationStatus statusFilter = null;
		for (ApplicationStatus st : ApplicationStatus.values()) {
			if (st.name().equals(status)) {
				statusFilter = st;
			}
		}
		Page<InternshipApplication> applications = applicationRepo.searchApplicants(id, q.trim().toLowerCase(),
				statusFilter,
				PageRequest.of(Pager.safePage(page), Pager.DEFAULT_SIZE, Sort.by(Sort.Direction.DESC, "id")));
		Pager pager = Pager.of(applications, request);
		if (pager.isPastEnd()) {
			return "redirect:" + pager.getLastUrl();
		}

		model.addAttribute("internship", internship);
		model.addAttribute("applications", applications.getContent());
		model.addAttribute("pager", pager);
		model.addAttribute("q", q.trim());
		model.addAttribute("status", statusFilter != null ? statusFilter.name() : "ALL");
		model.addAttribute("filtered", !q.isBlank() || statusFilter != null);
		return "manage-applicants";
	}

	@GetMapping("/admin-view-student")
	public String viewStudent(@RequestParam Integer id, @RequestParam Integer internshipId, Model model) {

		InternshipApplication app = applicationRepo.findByStudent_StudidAndInternship_Id(id, internshipId).orElse(null);

		if (app == null) {
			model.addAttribute("error", "Application not found");
			return "admin-student-profile";
		}

		model.addAttribute("app", app);
		model.addAttribute("student", app.getStudent());
		model.addAttribute("internship", app.getInternship());

		return "admin-student-profile";
	}

	@PostMapping("/admin/application/update")
	public String updateApplication(@RequestParam Integer appId, @RequestParam String action,
			@RequestParam Integer internshipId, RedirectAttributes ra) {

		InternshipApplication app = applicationRepo.findById(appId).orElse(null);

		if (app == null) {
			ra.addFlashAttribute("error", "Application not found");
			return "redirect:/admin-applicants?id=" + internshipId;
		}
		Internships i = app.getInternship();

		// 1) persist the status change first ...
		if ("accept".equals(action)) {
			app.setStatus(ApplicationStatus.ACCEPTED);
		} else if ("reject".equals(action)) {
			app.setStatus(ApplicationStatus.REJECTED);
		} else if ("select".equals(action)) {
			app.setStatus(ApplicationStatus.SELECTED);
		} else {
			ra.addFlashAttribute("error", "Unknown action");
			return "redirect:/admin-applicants?id=" + internshipId;
		}
		applicationRepo.save(app);
		notificationService.applicationStatusChanged(app);

		// 2) ... then notify; a mail failure must not lose the update or cause a 500
		try {
			if ("accept".equals(action)) {
				emailService.sendAcceptedMail(app.getEmail(), app.getFullName(), i.getTitle());
			} else if ("reject".equals(action)) {
				emailService.sendRejectionMail(app.getEmail(), app.getFullName(), i.getTitle(), i.getRole(),
						i.getType());
			} else {
				emailService.sendOfferLetter(app.getEmail(), app.getFullName(), i.getTitle(), i.getRole(),
						i.getType(), i.getLocation(), i.getStipend(), i.getDuration(), i.getStartDate());
			}
		} catch (RuntimeException e) {
			log.warn("Status mail failed for application {}: {}", app.getId(), e.getMessage());
		}

		if ("accept".equals(action)) {
			ra.addFlashAttribute("msg", app.getFullName() + " accepted successfully");
		} else if ("reject".equals(action)) {
			ra.addFlashAttribute("msg", app.getFullName() + " rejected");
		} else {
			ra.addFlashAttribute("msg", app.getFullName() + " selected & offer sent");
			return "redirect:/admin-final-selection?internshipId=" + internshipId;
		}

		return "redirect:/admin-applicants?id=" + internshipId;
	}

	@PostMapping("/admin/toggle-test")
	@Transactional
	public String toggleTest(@RequestParam Integer internshipId,
	                         @RequestParam(required = false) Boolean confirmRemove,
	                         RedirectAttributes ra) {

	    Internships i = internshipRepo.findById(internshipId).orElse(null);

	    if (i == null) {
	        ra.addFlashAttribute("error", "Internship not found ❌");
	        return "redirect:/manage-internships";
	    }

	    InternshipTest test = testRepo.findByInternshipId(internshipId);
	  
	    if (!i.getHasTest()) {
	        i.setHasTest(true);
	        internshipRepo.save(i);
	        ra.addFlashAttribute("msg", "✅ Test enabled. Now create/manage it");
	    }
	    
	    else {
	        
	        if (confirmRemove == null || !confirmRemove) {
	            ra.addFlashAttribute("error",
	                    "⚠️ Are you sure you want to remove the test? Click again to confirm.");

	            return "redirect:/manage-internships";
	        }

	        if (test != null) {
	            testRepo.delete(test);
	        }

	        i.setHasTest(false);
	        internshipRepo.save(i);

	        ra.addFlashAttribute("msg", "❌ Test removed successfully");
	    }

	    return "redirect:/manage-internships";
	}
	
}