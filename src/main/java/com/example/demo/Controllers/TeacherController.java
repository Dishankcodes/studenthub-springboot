package com.example.demo.Controllers;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.Service.ChatDirectoryService;
import com.example.demo.Service.FileStorageService;
import com.example.demo.entity.Announcement;
import com.example.demo.entity.Course;
import com.example.demo.entity.CourseFeedback;
import com.example.demo.entity.Enrollment;
import com.example.demo.entity.Teacher;
import com.example.demo.entity.TeacherProfile;
import com.example.demo.enums.AnnouncementAudience;
import com.example.demo.enums.AnnouncementType;
import com.example.demo.enums.TeacherStatus;
import com.example.demo.enums.UserType;
import com.example.demo.repository.AnnouncementRepository;
import com.example.demo.repository.CourseFeedbackRepository;
import com.example.demo.repository.CourseRepository;
import com.example.demo.repository.EnrollmentRepository;
import com.example.demo.repository.NoteCategoryRepository;
import com.example.demo.repository.TeacherNotesRepository;
import com.example.demo.repository.TeacherProfileRepo;
import com.example.demo.repository.TeacherRepository;

import jakarta.servlet.http.HttpSession;

@Controller
public class TeacherController {

	@Autowired
	private TeacherRepository teacherRepo;

	@Autowired
	private TeacherProfileRepo teacherProfileRepo;

	@Autowired
	private EnrollmentRepository enrollmentRepo;

	@Autowired
	private CourseFeedbackRepository feedbackRepo;

	@Autowired
	private NoteCategoryRepository categoryRepo;

	@Autowired
	private TeacherNotesRepository teacherNoteRepo;

	@Autowired
	private AnnouncementRepository announcementRepo;

	@Autowired
	private CourseRepository courseRepo;

	@Autowired
	private ChatDirectoryService chatDirectory;

	@Autowired
	private FileStorageService fileStorage;

	private boolean isBlocked(Teacher teacher) {
		return teacher.getStatus() == TeacherStatus.BLOCKED;
	}

	private boolean isSuspended(Teacher teacher) {
		return teacher.getStatus() == TeacherStatus.SUSPENDED;
	}

	/** The logged-in teacher (AuthInterceptor guarantees "teacherId" is set), or null if the row is gone. */
	private Teacher sessionTeacher(HttpSession session) {
		Integer teacherId = (Integer) session.getAttribute("teacherId");
		return teacherId == null ? null : teacherRepo.findById(teacherId).orElse(null);
	}

	@GetMapping("/teacher-students")
	public String teacherStudents(HttpSession session, Model model) {

		Teacher teacher = sessionTeacher(session);
		if (teacher == null) {
			session.invalidate();
			return "redirect:/teacher-auth";
		}
		Integer teacherId = teacher.getTeacherId();

		List<Enrollment> enrollments = enrollmentRepo.findByTeacherId(teacherId);

		Map<Integer, Integer> chatUserMap = new HashMap<>();

		List<Integer> studentIds = enrollments.stream().map(e -> e.getStudent().getStudid()).toList();
		chatDirectory.getOrCreateAll(studentIds, UserType.STUDENT)
				.forEach((studid, u) -> chatUserMap.put(studid, u.getId()));

		model.addAttribute("chatUserMap", chatUserMap);
		model.addAttribute("teacher", teacher);
		model.addAttribute("enrollments", enrollments);

		return "teacher-students";
	}

	@GetMapping("/teacher-feedback")
	public String teacherFeedback(HttpSession session, Model model) {

		Teacher teacher = sessionTeacher(session);
		if (teacher == null) {
			session.invalidate();
			return "redirect:/teacher-auth";
		}
		Integer teacherId = teacher.getTeacherId();

		List<CourseFeedback> feedbacks = feedbackRepo.findByTeacherId(teacherId);

		// group feedbacks by course
		Map<Course, List<CourseFeedback>> courseFeedbackMap = feedbacks.stream()
				.collect(Collectors.groupingBy(CourseFeedback::getCourse));

		// average rating per course
		Map<Integer, Double> avgRatingMap = courseFeedbackMap.entrySet().stream()
				.collect(Collectors.toMap(e -> e.getKey().getCourseId(),
						e -> e.getValue().stream().mapToInt(CourseFeedback::getRating).average().orElse(0.0)));

		model.addAttribute("courseFeedbackMap", courseFeedbackMap);
		model.addAttribute("avgRatingMap", avgRatingMap);
		model.addAttribute("teacher", teacher);

		return "teacher-feedback";
	}

	// ===== PROFILE =====
	@GetMapping("/teacher-profile")
	public String teacherProfile(HttpSession session, Model model) {

		Teacher teacher = sessionTeacher(session);
		if (teacher == null) {
			session.invalidate();
			return "redirect:/teacher-auth";
		}

		TeacherProfile profile = teacherProfileRepo.findByTeacherTeacherId(teacher.getTeacherId());

		if (profile == null) {
			profile = new TeacherProfile();
			profile.setTeacher(teacher);
		}

		model.addAttribute("teacher", teacher);
		model.addAttribute("profile", profile);

		return "teacher-profile";
	}

	@PostMapping("/teacher-profile")
	public String editTeacherProfile(@ModelAttribute("profile") TeacherProfile teacherProfile, HttpSession session) {

		Teacher teacher = sessionTeacher(session);
		if (teacher == null) {
			session.invalidate();
			return "redirect:/teacher-auth";
		}

		TeacherProfile profile = teacherProfileRepo.findByTeacherTeacherId(teacher.getTeacherId());

		if (profile == null) {
			profile = new TeacherProfile();
			profile.setTeacher(teacher);
		}

		profile.setQualification(teacherProfile.getQualification());
		profile.setSpecialist(teacherProfile.getSpecialist());
		profile.setExperience(teacherProfile.getExperience());
		profile.setBio(teacherProfile.getBio());

		teacherProfileRepo.save(profile);

		return "redirect:/teacher-profile";
	}

	@PostMapping("/teacher-profile/upload-image")
	public String uploadTeacherProfileImage(@RequestParam(value = "image", required = false) MultipartFile file,
			HttpSession session, RedirectAttributes ra) throws IOException {

		Teacher teacher = sessionTeacher(session);
		if (teacher == null) {
			session.invalidate();
			return "redirect:/teacher-auth";
		}
		Integer teacherId = teacher.getTeacherId();

		TeacherProfile profile = teacherProfileRepo.findByTeacherTeacherId(teacherId);

		if (profile == null) {
			profile = new TeacherProfile();
			profile.setTeacher(teacher);
		}

		try {
			// stored as /uploads/teacher/teacher_{id}_{timestamp}_{name} (same layout as before)
			String url = fileStorage.store(file, "teacher", FileStorageService.Kind.IMAGE, "teacher_" + teacherId);
			profile.setProfileImage(url);
		} catch (IllegalArgumentException e) {
			ra.addFlashAttribute("uploadError", e.getMessage());
			return "redirect:/teacher-profile";
		}

		teacherProfileRepo.save(profile);

		return "redirect:/teacher-profile";
	}

	@GetMapping("/logout")
	public String logout(HttpSession session) {
		session.invalidate();
		return "redirect:/teacher-auth";
	}

	@GetMapping("/teacher-activity")
	public String teacherNotesAndAnnoucments(Model model, HttpSession session) {

		Teacher teacher = sessionTeacher(session);
		if (teacher == null) {
			session.invalidate();
			return "redirect:/teacher-auth";
		}
		Integer teacherId = teacher.getTeacherId();

		model.addAttribute("myAnnouncements",
				announcementRepo.findByTeacherTeacherIdAndActiveTrueOrderByCreatedAtDesc(teacherId));

		model.addAttribute("adminAnnouncements",
				announcementRepo.findByTeacherIsNullAndActiveTrueOrderByCreatedAtDesc());
		model.addAttribute("allAnnouncements", announcementRepo.findForTeachers());
		model.addAttribute("categories", categoryRepo.findByActiveTrue());
		model.addAttribute("notes", teacherNoteRepo.findByTeacherTeacherId(teacherId));
		model.addAttribute("teacher", teacher);
		return "teacher-activity";
	}

	@PostMapping("/teacher-announcement/create")
	public String createTeacherAnnouncement(@RequestParam(required = false) Integer courseId,
			@RequestParam String title, @RequestParam String message,
			@RequestParam(required = false) MultipartFile file, HttpSession session, RedirectAttributes ra)
			throws IOException {

		Teacher teacher = sessionTeacher(session);
		if (teacher == null) {
			session.invalidate();
			return "redirect:/teacher-auth";
		}

		if (isBlocked(teacher)) {
			return "redirect:/teacher-activity?error=blocked";
		}

		if (isSuspended(teacher)) {
			return "redirect:/teacher-activity?error=suspended";
		}

		Announcement a = new Announcement();
		a.setTitle(title);
		a.setMessage(message);
		a.setTeacher(teacher);
		a.setType(AnnouncementType.GENERAL);
		a.setAudience(AnnouncementAudience.STUDENTS);

		if (courseId != null) {
			Course course = courseRepo.findById(courseId).orElse(null);
			// a teacher may only target their own course
			if (course == null || course.getTeacher() == null
					|| !teacher.getTeacherId().equals(course.getTeacher().getTeacherId())) {
				return "redirect:/teacher-activity";
			}
			a.setCourse(course);
		}

		if (file != null && !file.isEmpty()) {
			String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
			String lower = original.toLowerCase(Locale.ROOT);
			boolean image = lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
					|| lower.endsWith(".gif") || lower.endsWith(".webp");
			try {
				String url = fileStorage.store(file, "announcements",
						image ? FileStorageService.Kind.IMAGE : FileStorageService.Kind.DOCUMENT);
				a.setAttachmentUrl(url);
				// display name only (escaped by Thymeleaf); keep just the last path segment
				String displayName = original.replace('\\', '/');
				displayName = displayName.substring(displayName.lastIndexOf('/') + 1);
				a.setAttachmentName(displayName.length() > 200 ? displayName.substring(0, 200) : displayName);
			} catch (IllegalArgumentException e) {
				ra.addFlashAttribute("uploadError", e.getMessage());
				return "redirect:/teacher-activity";
			}
		}

		announcementRepo.save(a);

		return "redirect:/teacher-activity?created";
	}
}
