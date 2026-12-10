package com.example.demo.Controllers;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.demo.dto.AdminCourseSummaryDTO;
import com.example.demo.entity.Admin;
import com.example.demo.entity.Course;
import com.example.demo.entity.CourseFeedback;
import com.example.demo.entity.Enrollment;
import com.example.demo.enums.CourseStatus;
import com.example.demo.enums.CourseType;
import com.example.demo.repository.AdminRepository;
import com.example.demo.repository.CourseFeedbackRepository;
import com.example.demo.repository.CourseRepository;
import com.example.demo.repository.EnrollmentRepository;
import com.example.demo.repository.InstructorFeedbackRepository;
import com.example.demo.util.Pager;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@Controller
public class AdminManageCourseController {

	@Autowired
	private AdminRepository adminRepo;

	@Autowired
	private CourseRepository courseRepo;

	@Autowired
	private CourseFeedbackRepository feedbackRepo;

	@Autowired
	private InstructorFeedbackRepository instructorFeedbackRepo;

	@Autowired
	private EnrollmentRepository enrollmentRepo;
	
	@GetMapping("/manage-courses")
	public String admin_courses(HttpSession session, Model model, HttpServletRequest request,
			@RequestParam(required = false) Integer page, @RequestParam(defaultValue = "") String q,
			@RequestParam(required = false) CourseStatus status, @RequestParam(required = false) CourseType type) {

		Object username = session.getAttribute("adminUsername");
		if (username == null) {
			String email = (String) session.getAttribute("adminEmail");
			Admin admin = email != null ? adminRepo.findByEmail(email).orElse(null) : null;
			username = admin != null ? admin.getUsername() : "Admin";
		}

		Page<AdminCourseSummaryDTO> courses = courseRepo.searchAdminCourseSummary(q.trim().toLowerCase(), status, type,
				PageRequest.of(Pager.safePage(page), Pager.DEFAULT_SIZE));

		Pager pager = Pager.of(courses, request);
		if (pager.isPastEnd()) {
			return "redirect:" + pager.getLastUrl();
		}
		model.addAttribute("courses", courses.getContent());
		model.addAttribute("pager", pager);
		model.addAttribute("q", q.trim());
		model.addAttribute("status", status);
		model.addAttribute("type", type);
		model.addAttribute("username", username);
		return "manage-courses";
	}

	@PostMapping("/manage-course/status/{id}")
	public String updateCourseStatus(@PathVariable Integer id, @RequestParam CourseStatus status,
			@RequestParam(required = false) String returnTo) {

		Course course = courseRepo.findById(id).orElse(null);
		if (course == null) {
			return "redirect:/manage-courses";
		}
		course.setStatus(status);
		courseRepo.save(course);

		return "redirect:" + Pager.safeReturn(returnTo, "/manage-courses") + "#course-" + id;
	}

	@PostMapping("/manage-course/delete/{id}")
	public String deleteCourse(@PathVariable Integer id, HttpSession session,
			@RequestParam(required = false) String returnTo) {

		if (session.getAttribute("adminEmail") == null) {
			return "redirect:/admin-login";
		}

		Course course = courseRepo.findById(id).orElse(null);
		if (course == null) {
			return "redirect:/manage-courses";
		}
		course.setStatus(CourseStatus.DELETED);
		courseRepo.save(course);

		return "redirect:" + Pager.safeReturn(returnTo, "/manage-courses");
	}

	@GetMapping("/admin-course/view/{id}")
	public String viewCourse(@PathVariable Integer id, Model model) {

		List<Course> found = courseRepo.findAllWithStructure(id);

		if (found == null || found.isEmpty()) {
			return "redirect:/manage-courses";
		}

		Course course = found.get(0);

		List<CourseFeedback> feedbacks = feedbackRepo.findByCourseCourseId(id);

		double avgRating = feedbacks.stream().mapToInt(CourseFeedback::getRating).average().orElse(0.0);

		double avgInstructorRating = 0.0;
		Long totalInstructorReviews = 0L;
		if (course.getTeacher() != null) {
			Integer teacherId = course.getTeacher().getTeacherId();
			avgInstructorRating = instructorFeedbackRepo.getAverageRating(teacherId);
			totalInstructorReviews = instructorFeedbackRepo.getTotalRatings(teacherId);
		}

		 List<Enrollment> enrollments = enrollmentRepo.findByCourseCourseId(id);

		 
		model.addAttribute("course", course);
		model.addAttribute("feedbacks", feedbacks);
		model.addAttribute("avgRating", avgRating);
		model.addAttribute("reviewCount", feedbacks.size());
		model.addAttribute("avgInstructorRating", avgInstructorRating);
		model.addAttribute("totalInstructorReviews", totalInstructorReviews);
		 model.addAttribute("enrollments", enrollments);

		return "admin-course-view";
	}
}
