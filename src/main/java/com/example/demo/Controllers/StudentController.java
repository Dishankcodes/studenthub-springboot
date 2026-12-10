package com.example.demo.Controllers;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.Service.ChatDirectoryService;
import com.example.demo.entity.Announcement;
import com.example.demo.entity.ChatUser;
import com.example.demo.entity.Connection;
import com.example.demo.entity.Course;
import com.example.demo.entity.CourseCertificate;
import com.example.demo.entity.CourseFeedback;
import com.example.demo.entity.Enrollment;
import com.example.demo.entity.InstructorFeedback;
import com.example.demo.entity.InternshipApplication;
import com.example.demo.entity.Student;
import com.example.demo.entity.Teacher;
import com.example.demo.entity.TeacherNotes;
import com.example.demo.enums.AnnouncementAudience;
import com.example.demo.enums.ConnectionStatus;
import com.example.demo.enums.CourseStatus;
import com.example.demo.enums.UserType;
import com.example.demo.repository.AnnouncementRepository;
import com.example.demo.repository.ApplicationRepository;
import com.example.demo.repository.ChatUserRepository;
import com.example.demo.repository.ConnectionRepository;
import com.example.demo.repository.CourseCertificateRepository;
import com.example.demo.repository.CourseFeedbackRepository;
import com.example.demo.repository.CourseRepository;
import com.example.demo.repository.EnrollmentRepository;
import com.example.demo.repository.InstructorFeedbackRepository;
import com.example.demo.repository.LessonProgressRepository;
import com.example.demo.repository.NoteCategoryRepository;
import com.example.demo.repository.StudentRepository;
import com.example.demo.repository.TeacherNotesRepository;
import com.example.demo.repository.TeacherRepository;

import jakarta.servlet.http.HttpSession;

@Controller
public class StudentController {

	@Autowired
	private CourseCertificateRepository certificateRepo;

	@Autowired
	private EnrollmentRepository enrollmentRepo;

	@Autowired
	private CourseRepository courseRepo;

	@Autowired
	private CourseFeedbackRepository feedbackRepo;

	@Autowired
	private StudentRepository studentRepo;

	@Autowired
	private InstructorFeedbackRepository instructorFeedbackRepo;

	@Autowired
	private TeacherRepository teacherRepo;

	@Autowired
	private TeacherNotesRepository teacherNoteRepo;

	@Autowired
	private NoteCategoryRepository categoryRepo;

	@Autowired
	private AnnouncementRepository announcementRepo;

	@Autowired
	private LessonProgressRepository lessonProgressRepo;

	@Autowired
	private ConnectionRepository connectionRepo;

	@Autowired
	private ChatUserRepository chatUserRepo;

	@Autowired
	private ApplicationRepository applicationRepo;

	@Autowired
	private ChatDirectoryService chatDirectory;
	
	
	@GetMapping("/student-dashboard")
	public String student_dashboard(HttpSession session, Model model) {

		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null) {
			return "redirect:/student-login";
		}

		List<Enrollment> enrollments = enrollmentRepo.findByStudentStudid(studentId);

		List<Course> enrolledCourses = enrollments.stream().map(Enrollment::getCourse).toList();

		List<Course> completedCourses = enrollments.stream().filter(e -> e.getCompletedAt() != null)
				.map(Enrollment::getCourse).toList();

		List<Course> inProgressCourses = enrollments.stream().filter(e -> e.getCompletedAt() == null)
				.map(Enrollment::getCourse).toList();

		if (inProgressCourses.size() > 4) {
			inProgressCourses = inProgressCourses.subList(0, 4);
		}

		List<CourseCertificate> certificates = certificateRepo.findByStudentStudid(studentId);

		// ===== ANNOUNCEMENTS (for everyone / students / courses I'm enrolled in) =====
		List<Announcement> all = announcementRepo.findByActiveTrueOrderByPinnedDescCreatedAtDesc();

		java.util.Set<Integer> enrolledCourseIds = enrollments.stream().map(Enrollment::getCourse)
				.filter(java.util.Objects::nonNull).map(Course::getCourseId).collect(java.util.stream.Collectors.toSet());

		List<Announcement> announcements = all.stream()
				.filter(a -> a.getAudience() == AnnouncementAudience.ALL
						|| a.getAudience() == AnnouncementAudience.STUDENTS
						|| (a.getAudience() == AnnouncementAudience.ENROLLED && a.getCourse() != null
								&& enrolledCourseIds.contains(a.getCourse().getCourseId())))
				.limit(5).toList();

		// ===== CLASSROOM NOTES =====
		List<TeacherNotes> notes = teacherNoteRepo.findTop5ByApprovedTrueOrderByUploadedAtDesc();

		int enrolledCount = enrolledCourses.size();
		int completedCount = completedCourses.size();
		int certificateCount = certificates.size();
		int inProgressCount = inProgressCourses.size();

		// ===== WEEKLY ACTIVITY ====
		// last 7 days (oldest first, today last); days without activity show 0
		LocalDate today = LocalDate.now();
		LocalDate firstDay = today.minusDays(6);
		Map<LocalDate, Long> perDay = new HashMap<>();
		for (LocalDateTime t : lessonProgressRepo.findCompletionTimesSince(studentId, firstDay.atStartOfDay())) {
			if (t != null) {
				perDay.merge(t.toLocalDate(), 1L, Long::sum);
			}
		}
		List<Long> weeklyActivity = new ArrayList<>();
		List<String> weeklyLabels = new ArrayList<>();
		for (int d = 0; d < 7; d++) {
			LocalDate day = firstDay.plusDays(d);
			weeklyActivity.add(perDay.getOrDefault(day, 0L));
			weeklyLabels.add(day.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH));
		}

		// ===== CONNECTIONS (first 5) =====
		ChatUser me = chatUserRepo.findByRefIdAndType(studentId, UserType.STUDENT).orElse(null);

		List<ChatUser> list = new ArrayList<>();

		if (me != null) {

			List<Connection> connections = connectionRepo.findBySenderIdAndStatusOrReceiverIdAndStatus(me.getId(),
					ConnectionStatus.ACCEPTED, me.getId(), ConnectionStatus.ACCEPTED);

			for (Connection c : connections) {
				if (c.getSender() == null || c.getReceiver() == null)
					continue;
				ChatUser other = c.getSender().getId().equals(me.getId()) ? c.getReceiver() : c.getSender();
				list.add(other);
			}
		}

		if (list.size() > 5) {
			list = list.subList(0, 5);
		}

		// names / images in two queries instead of one per contact
		ChatDirectoryService.Directory directory = chatDirectory.resolve(list);
		Map<Integer, String> nameMap = directory.nameMap();
		Map<Integer, String> imageMap = directory.imageMap();

		ChatUser admin = chatUserRepo.findByRefIdAndType(1, UserType.ADMIN).orElse(null);

		model.addAttribute("adminUser", admin);

		// ===== INTERNSHIP DATA =====
		List<InternshipApplication> internshipApps = applicationRepo.findByStudent_Studid(studentId);

		List<InternshipApplication> recentInternships = internshipApps.stream().limit(3).toList();

		List<String> activities = new ArrayList<>();

		activities.add("You enrolled in a course");
		activities.add("You completed a course");
		activities.add("Internship application submitted");
		activities.add("Certificate generated");

		model.addAttribute("activities", activities);
		model.addAttribute("recentInternships", recentInternships);

		model.addAttribute("connections", list);
		model.addAttribute("nameMap", nameMap);
		model.addAttribute("imageMap", imageMap);
		model.addAttribute("enrolledCount", enrolledCount);
		model.addAttribute("completedCount", completedCount);
		model.addAttribute("certificateCount", certificateCount);
		model.addAttribute("inProgressCount", inProgressCount);
		model.addAttribute("continueCourses", inProgressCourses);
		model.addAttribute("announcements", announcements);
		model.addAttribute("recentNotes", notes);
		model.addAttribute("certificates", certificates);
		model.addAttribute("weeklyActivity", weeklyActivity);
		model.addAttribute("weeklyLabels", weeklyLabels);

		return "student-dashboard";
	}

	@GetMapping("/student-learning")
	public String student_learning(HttpSession session, Model model) {

		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null) {
			return "redirect:/student-login";
		}

		List<Enrollment> enrollments = enrollmentRepo.findByStudentStudid(studentId);

		List<Course> completedCourses = enrollments.stream().filter(e -> e.getCompletedAt() != null)
				.map(Enrollment::getCourse).toList();

		List<CourseCertificate> certificates = certificateRepo.findByStudentStudid(studentId);

		Map<Integer, Boolean> courseFeedbackMap = new HashMap<>();

		if (!completedCourses.isEmpty()) {
			java.util.Set<Integer> reviewedCourseIds = new java.util.HashSet<>(
					feedbackRepo.findReviewedCourseIds(studentId));

			for (Course course : completedCourses) {
				courseFeedbackMap.put(course.getCourseId(), reviewedCourseIds.contains(course.getCourseId()));
			}
		}

		List<Course> recommendedCourses = courseRepo.findByStatus(CourseStatus.PUBLISHED);

		recommendedCourses.removeIf(course -> completedCourses.contains(course));

		if (recommendedCourses.size() > 6) {
			recommendedCourses = recommendedCourses.subList(0, 6);
		}

		model.addAttribute("recommendedCourses", recommendedCourses);
		model.addAttribute("courseFeedbackMap", courseFeedbackMap);
		model.addAttribute("certificates", certificates);
		model.addAttribute("completedCourses", completedCourses);

		return "student-learning";
	}

	@GetMapping("/student-stuff")
	public String student_stuff(@RequestParam(required = false) Integer category,
	                           @RequestParam(required = false) String q,
	                           Model model,
	                           HttpSession session) {

		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null)
			return "redirect:/student-login";

	    model.addAttribute("categories", categoryRepo.findByActiveTrue());

	    List<TeacherNotes> notes = teacherNoteRepo.search(category, q);

	    boolean hasAnyNotes = teacherNoteRepo.countApprovedNotes() > 0;

	    List<Integer> enrolledCourseIds =
	            enrollmentRepo.findByStudentStudid(studentId)
	                    .stream()
	                    .filter(e -> e.getCourse() != null)
	                    .map(e -> e.getCourse().getCourseId())
	                    .toList();

	    List<Announcement> announcements;

	    if (enrolledCourseIds.isEmpty()) {
	        announcements = announcementRepo.findForStudents();
	    } else {
	        announcements = announcementRepo.findForStudentWithEnrollments(enrolledCourseIds);
	    }

	    model.addAttribute("notes", notes);
	    model.addAttribute("hasAnyNotes", hasAnyNotes);
	    model.addAttribute("announcements", announcements);
	    model.addAttribute("selectedCategory", category);
	    model.addAttribute("q", q);

	    return "student-stuff";
	}

	@GetMapping("/student-feedback")
	public String studentFeedback(HttpSession session, Model model) {

		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null)
			return "redirect:/student-login";

		List<Enrollment> enrollments = enrollmentRepo.findByStudentStudid(studentId);

		List<Course> completedCourses = enrollments.stream().filter(e -> e.getCompletedAt() != null)
				.map(Enrollment::getCourse).toList();

		List<Teacher> completedTeachers = enrollments.stream().filter(e -> e.getCompletedAt() != null)
				.map(e -> e.getCourse().getTeacher()).distinct().toList();

		model.addAttribute("feedbackMode", "LIST");
		model.addAttribute("completedTeachers", completedTeachers);
		model.addAttribute("completedCourses", completedCourses);
		model.addAttribute("courseSelected", false);
		model.addAttribute("courseFeedbackSubmitted", false);
		model.addAttribute("canRateInstructor", false);
		model.addAttribute("instructorFeedbackGiven", false);
		model.addAttribute("teacher", null);

		return "student-feedback";
	}

	@GetMapping("/student-feedback/{courseId}")
	public String feedbackPage(@PathVariable Integer courseId, HttpSession session, Model model) {

		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null)
			return "redirect:/student-login";

		boolean enrolled = enrollmentRepo.existsByStudentStudidAndCourseCourseId(studentId, courseId);

		if (!enrolled)
			return "redirect:/student-course-details?courseId=" + courseId;

		Course course = courseRepo.findById(courseId).orElse(null);
		if (course == null || course.getTeacher() == null)
			return "redirect:/student-feedback";

		Teacher teacher = course.getTeacher();

		boolean courseFeedbackGiven = feedbackRepo.existsByCourseCourseIdAndStudentStudid(courseId, studentId);

		boolean canRateInstructor = canRateInstructor(studentId, teacher.getTeacherId());

		boolean instructorFeedbackGiven = instructorFeedbackRepo
				.existsByTeacherTeacherIdAndStudentStudid(teacher.getTeacherId(), studentId);

		model.addAttribute("feedbackMode", "DIRECT");
		model.addAttribute("course", course);
		model.addAttribute("teacher", teacher);
		model.addAttribute("courseSelected", true);
		model.addAttribute("courseFeedbackSubmitted", courseFeedbackGiven);
		model.addAttribute("canRateInstructor", canRateInstructor);
		model.addAttribute("instructorFeedbackGiven", instructorFeedbackGiven);

		return "student-feedback";
	}

	@PostMapping("/student-feedback/{courseId}")
	public String submitFeedback(@PathVariable Integer courseId, @RequestParam(required = false) Integer rating,
			@RequestParam(required = false) String comment, HttpSession session, RedirectAttributes ra) {

		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null)
			return "redirect:/student-login";

		// only enrolled students may review a course
		if (!enrollmentRepo.existsByStudentStudidAndCourseCourseId(studentId, courseId)) {
			return "redirect:/student-course-details?courseId=" + courseId;
		}

		if (feedbackRepo.existsByCourseCourseIdAndStudentStudid(courseId, studentId)) {
			return "redirect:/student-feedback/" + courseId;
		}

		if (rating == null || rating < 1 || rating > 5) {
			ra.addFlashAttribute("error", "Please select a rating between 1 and 5");
			return "redirect:/student-feedback/" + courseId;
		}

		Course course = courseRepo.findById(courseId).orElse(null);
		Student student = studentRepo.findById(studentId).orElse(null);
		if (course == null || student == null)
			return "redirect:/student-feedback";

		CourseFeedback feedback = new CourseFeedback();
		feedback.setCourse(course);
		feedback.setStudent(student);
		feedback.setRating(rating);
		feedback.setComment(trimComment(comment));

		feedbackRepo.save(feedback);

		return "redirect:/student-feedback/" + courseId;
	}

	@GetMapping("/student-feedback/instructor/{teacherId}")
	public String instructorFeedbackPage(@PathVariable Integer teacherId, HttpSession session, Model model) {

		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null)
			return "redirect:/student-login";

		Teacher teacher = teacherRepo.findById(teacherId).orElse(null);
		if (teacher == null)
			return "redirect:/student-feedback";

		boolean canRateInstructor = canRateInstructor(studentId, teacherId);

		boolean instructorFeedbackGiven = instructorFeedbackRepo.existsByTeacherTeacherIdAndStudentStudid(teacherId,
				studentId);

		model.addAttribute("feedbackMode", "DIRECT");
		model.addAttribute("teacher", teacher);
		model.addAttribute("canRateInstructor", canRateInstructor);
		model.addAttribute("instructorFeedbackGiven", instructorFeedbackGiven);
		model.addAttribute("courseSelected", false);

		return "student-feedback";
	}

	@PostMapping("/student-feedback/instructor/{teacherId}")
	public String submitInstructorFeedback(@PathVariable Integer teacherId,
			@RequestParam(required = false) Integer rating, @RequestParam(required = false) String comment,
			HttpSession session, RedirectAttributes ra) {

		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null)
			return "redirect:/student-login";

		// only students who completed a course of this teacher may rate them
		if (!canRateInstructor(studentId, teacherId)) {
			return "redirect:/student-feedback";
		}

		if (instructorFeedbackRepo.existsByTeacherTeacherIdAndStudentStudid(teacherId, studentId)) {
			return "redirect:/student-feedback";
		}

		if (rating == null || rating < 1 || rating > 5) {
			ra.addFlashAttribute("error", "Please select a rating between 1 and 5");
			return "redirect:/student-feedback/instructor/" + teacherId;
		}

		Teacher teacher = teacherRepo.findById(teacherId).orElse(null);
		Student student = studentRepo.findById(studentId).orElse(null);
		if (teacher == null || student == null)
			return "redirect:/student-feedback";

		InstructorFeedback feedback = new InstructorFeedback();
		feedback.setTeacher(teacher);
		feedback.setStudent(student);
		feedback.setRating(rating);
		feedback.setComment(trimComment(comment));

		instructorFeedbackRepo.save(feedback);

		return "redirect:/student-feedback";
	}

	private static String trimComment(String comment) {
		if (comment == null)
			return null;
		String c = comment.trim();
		return c.length() > 2000 ? c.substring(0, 2000) : c;
	}

	private boolean canRateInstructor(Integer studentId, Integer teacherId) {

		List<Enrollment> enrollments = enrollmentRepo.findByStudentStudid(studentId);

		return enrollments.stream().filter(e -> e.getCompletedAt() != null)
				.anyMatch(e -> e.getCourse() != null && e.getCourse().getTeacher() != null
						&& teacherId.equals(e.getCourse().getTeacher().getTeacherId()));
	}
}