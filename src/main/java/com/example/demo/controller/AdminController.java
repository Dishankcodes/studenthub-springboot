package com.example.demo.controller;

import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.entity.ChatRoom;
import com.example.demo.entity.ChatUser;
import com.example.demo.entity.Course;
import com.example.demo.entity.CourseCertificate;
import com.example.demo.entity.Enrollment;
import com.example.demo.entity.InstructorFeedback;
import com.example.demo.entity.InternshipApplication;
import com.example.demo.entity.Student;
import com.example.demo.entity.Teacher;
import com.example.demo.entity.TeacherNotes;
import com.example.demo.entity.TeacherProfile;
import com.example.demo.enums.ApplicationStatus;
import com.example.demo.enums.CourseStatus;
import com.example.demo.enums.TeacherStatus;
import com.example.demo.enums.UserType;
import com.example.demo.repository.AnnouncementRepository;
import com.example.demo.repository.ApplicationRepository;
import com.example.demo.repository.ChatMessageRepository;
import com.example.demo.repository.ChatRoomRepository;
import com.example.demo.repository.ChatUserRepository;
import com.example.demo.repository.ConnectionRepository;
import com.example.demo.repository.CourseCertificateRepository;
import com.example.demo.repository.CourseFeedbackRepository;
import com.example.demo.repository.CourseRepository;
import com.example.demo.repository.EnrollmentRepository;
import com.example.demo.repository.InstructorFeedbackRepository;
import com.example.demo.repository.InternshipCertificateRepository;
import com.example.demo.repository.InternshipRepository;
import com.example.demo.repository.InternshipTestAttemptRepository;
import com.example.demo.repository.StudentRepository;
import com.example.demo.repository.TeacherNotesRepository;
import com.example.demo.repository.TeacherProfileRepo;
import com.example.demo.repository.TeacherRepository;
import com.example.demo.util.Pager;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@Controller
public class AdminController {

	@Autowired
	private StudentRepository studentRepo;

	@Autowired
	private com.example.demo.repository.StudentNotificationRepository notificationRepo;

	@Autowired
	private TeacherRepository teacherRepo;

	@Autowired
	private TeacherProfileRepo teacherProfileRepo;

	@Autowired
	private InstructorFeedbackRepository instructorFeedbackRepo;

	@Autowired
	private CourseCertificateRepository certificateRepo;

	@Autowired
	private EnrollmentRepository enrollmentRepo;

	@Autowired
	private ApplicationRepository applicationRepo;

	@Autowired
	private ChatUserRepository chatUserRepo;

	@Autowired
	private CourseRepository courseRepo;

	@Autowired
	private InternshipRepository internshipRepo;

	@Autowired
	private CourseFeedbackRepository feedbackRepo;

	@Autowired
	private InternshipTestAttemptRepository attemptRepo;

	@Autowired
	private InternshipCertificateRepository internshipCertRepo;

	@Autowired
	private ChatRoomRepository chatRoomRepo;

	@Autowired
	private ChatMessageRepository chatMessageRepo;

	@Autowired
	private ConnectionRepository connectionRepo;

	@Autowired
	private TeacherNotesRepository notesRepo;

	@Autowired
	private AnnouncementRepository announcementRepo;

	@GetMapping("/admin-dashboard")
	public String admin_dashboard(HttpSession session, Model model) {

		if (session.getAttribute("adminEmail") == null) {
			return "redirect:/admin-login";
		}

		String username = (String) session.getAttribute("adminUsername");

		// ===== COUNTS =====
		long totalStudents = studentRepo.count();
		long totalTeachers = teacherRepo.count();
		long totalInternships = internshipRepo.count();
		long totalEnrollments = enrollmentRepo.count();
		long totalFeedback = feedbackRepo.count();

		// one GROUP BY query each instead of a count per status
		Map<CourseStatus, Long> courseCounts = new EnumMap<>(CourseStatus.class);
		long totalCourses = 0;
		for (Object[] row : courseRepo.countGroupedByStatus()) {
			long n = (Long) row[1];
			totalCourses += n;
			if (row[0] != null) {
				courseCounts.put((CourseStatus) row[0], n);
			}
		}
		Map<ApplicationStatus, Long> appCounts = new EnumMap<>(ApplicationStatus.class);
		long totalApplications = 0;
		for (Object[] row : applicationRepo.countGroupedByStatus()) {
			long n = (Long) row[1];
			totalApplications += n;
			if (row[0] != null) {
				appCounts.put((ApplicationStatus) row[0], n);
			}
		}
		long selected = appCounts.getOrDefault(ApplicationStatus.SELECTED, 0L)
				+ appCounts.getOrDefault(ApplicationStatus.COMPLETED, 0L);
		long completed = enrollmentRepo.countByCompletedAtIsNotNull();

		// ===== SEND =====
		model.addAttribute("username", username);
		model.addAttribute("totalStudents", totalStudents);
		model.addAttribute("totalTeachers", totalTeachers);
		model.addAttribute("totalCourses", totalCourses);
		model.addAttribute("totalInternships", totalInternships);
		model.addAttribute("totalEnrollments", totalEnrollments);
		model.addAttribute("totalApplications", totalApplications);
		model.addAttribute("totalFeedback", totalFeedback);

		// ===== CARD FOOTERS (real figures, no placeholders) =====
		model.addAttribute("studentsLearning", enrollmentRepo.countDistinctAllStudents());
		model.addAttribute("activeTeachers", teacherRepo.countByStatus(TeacherStatus.ACTIVE));
		model.addAttribute("publishedCourses", courseCounts.getOrDefault(CourseStatus.PUBLISHED, 0L));
		model.addAttribute("draftCourses", courseCounts.getOrDefault(CourseStatus.DRAFT, 0L));
		model.addAttribute("internshipsWithTest", internshipRepo.countByHasTestTrue());
		model.addAttribute("completedEnrollments", completed);
		model.addAttribute("selectedApplications", appCounts.getOrDefault(ApplicationStatus.SELECTED, 0L));
		model.addAttribute("newApplications", appCounts.getOrDefault(ApplicationStatus.APPLIED, 0L));
		model.addAttribute("avgCourseRating", feedbackRepo.averageRatingAll());
		model.addAttribute("totalRevenue", enrollmentRepo.totalPaidRevenue());

		// ===== KPIs =====
		model.addAttribute("totalUsers", totalStudents + totalTeachers);
		model.addAttribute("completionRate", totalEnrollments == 0 ? 0 : Math.round(completed * 100.0 / totalEnrollments));
		model.addAttribute("internshipSuccessRate",
				totalApplications == 0 ? 0 : Math.round(selected * 100.0 / totalApplications));
		model.addAttribute("certificatesIssued", certificateRepo.count() + internshipCertRepo.count());

		// ===== ACTIVITY LISTS =====
		PageRequest top5 = PageRequest.of(0, 5);
		model.addAttribute("topCourses", enrollmentRepo.countEnrollmentsPerCourse(top5));
		model.addAttribute("topInternships", applicationRepo.countApplicationsPerInternship(top5));
		model.addAttribute("recentEnrollments", enrollmentRepo.findTop5ByOrderByEnrolledAtDesc());
		model.addAttribute("recentApplications", applicationRepo.findTop5ByOrderByIdDesc());
		model.addAttribute("appliedCount", appCounts.getOrDefault(ApplicationStatus.APPLIED, 0L));
		model.addAttribute("testSubmittedCount", appCounts.getOrDefault(ApplicationStatus.TEST_SUBMITTED, 0L));
		model.addAttribute("selectedCount", selected);
		model.addAttribute("latestAnnouncement",
				announcementRepo.findByActiveTrueOrderByPinnedDescCreatedAtDesc().stream().findFirst().orElse(null));

		return "admin-dashboard";
	}

	@GetMapping("/manage-students")
	public String admin_student(HttpSession session, Model model, HttpServletRequest request,
			@RequestParam(required = false) Integer page, @RequestParam(defaultValue = "") String q,
			@RequestParam(defaultValue = "") String college) {

		if (session.getAttribute("adminEmail") == null) {
			return "redirect:/admin-login";
		}

		String term = q.trim().toLowerCase();
		String collegeTerm = college.trim().toLowerCase();
		Page<Student> students = studentRepo.searchForAdmin(term, collegeTerm,
				PageRequest.of(Pager.safePage(page), Pager.DEFAULT_SIZE, Sort.by(Sort.Direction.DESC, "studid")));

		Pager pager = Pager.of(students, request);
		if (pager.isPastEnd()) {
			return "redirect:" + pager.getLastUrl();
		}
		model.addAttribute("students", students.getContent());
		model.addAttribute("pager", pager);
		model.addAttribute("q", q.trim());
		model.addAttribute("college", college.trim());
		model.addAttribute("collegeList", studentRepo.findDistinctColleges());
		model.addAttribute("username", session.getAttribute("adminUsername"));

		return "manage-students";
	}

	@PostMapping("/admin-student/delete/{studId}")
	@Transactional
	public String deleteStudent(@PathVariable Integer studId, RedirectAttributes ra, HttpSession session,
			@RequestParam(required = false) String returnTo) {

		if (session.getAttribute("adminEmail") == null) {
			return "redirect:/admin-login";
		}

		Student student = studentRepo.findById(studId).orElse(null);
		if (student == null) {
			ra.addFlashAttribute("error", "Student not found");
			return "redirect:/manage-students";
		}

		// Remove every row that references the student (FKs), children before parents.
		attemptRepo.deleteByStudent_Studid(studId); // cascades to the attempts' test answers
		internshipCertRepo.deleteByStudentStudid(studId);
		applicationRepo.deleteByStudent_Studid(studId);
		notificationRepo.deleteByStudentId(studId);
		certificateRepo.deleteByStudentStudid(studId);
		feedbackRepo.deleteByStudentStudid(studId);
		instructorFeedbackRepo.deleteByStudentStudid(studId);

		// Chat identity of the student: messages -> rooms -> connections -> chat user
		ChatUser chatUser = chatUserRepo.findByRefIdAndType(studId, UserType.STUDENT).orElse(null);
		if (chatUser != null) {
			Integer chatUserId = chatUser.getId();
			List<ChatRoom> rooms = chatRoomRepo.findByUser1IdOrUser2Id(chatUserId, chatUserId);
			for (ChatRoom room : rooms) {
				chatMessageRepo.deleteByChatRoom_Id(room.getId());
			}
			chatMessageRepo.deleteBySender_Id(chatUserId);
			chatRoomRepo.deleteAll(rooms);
			connectionRepo.deleteBySender_IdOrReceiver_Id(chatUserId, chatUserId);
			chatUserRepo.delete(chatUser);
		}

		// enrollments and lesson progress are removed by cascade from Student
		studentRepo.delete(student);

		ra.addFlashAttribute("success", "✅ Student deleted permanently");

		return "redirect:" + Pager.safeReturn(returnTo, "/manage-students");
	}

	@GetMapping("/manage-teachers")
	public String admin_instructor(HttpSession session, Model model, HttpServletRequest request,
			@RequestParam(required = false) Integer page, @RequestParam(defaultValue = "") String q,
			@RequestParam(required = false) TeacherStatus status) {

		if (session.getAttribute("adminEmail") == null) {
			return "redirect:/admin-login";
		}

		Page<Teacher> teachers = teacherRepo.searchForAdmin(q.trim().toLowerCase(), status,
				PageRequest.of(Pager.safePage(page), Pager.DEFAULT_SIZE, Sort.by(Sort.Direction.DESC, "teacherId")));

		Pager pager = Pager.of(teachers, request);
		if (pager.isPastEnd()) {
			return "redirect:" + pager.getLastUrl();
		}
		model.addAttribute("teachers", teachers.getContent());
		model.addAttribute("pager", pager);
		model.addAttribute("q", q.trim());
		model.addAttribute("status", status);
		model.addAttribute("username", session.getAttribute("adminUsername"));

		return "manage-instructor";
	}

	@GetMapping("/admin-instructor-view/{teacherId}")
	public String viewInstructorAndFeedback(@PathVariable Integer teacherId, Model model, HttpSession session) {

		if (session.getAttribute("adminEmail") == null) {
			return "redirect:/admin-login";
		}

		Teacher teacher = teacherRepo.findById(teacherId).orElse(null);

		if (teacher == null) {
			return "redirect:/manage-teachers";
		}

		TeacherProfile profile = teacherProfileRepo.findByTeacherTeacherId(teacherId);

		List<InstructorFeedback> feedbacks = instructorFeedbackRepo.findByTeacherTeacherId(teacherId);

		double avgRating = instructorFeedbackRepo.getAverageRating(teacherId);
		Long totalRatings = instructorFeedbackRepo.getTotalRatings(teacherId);

		if (avgRating == 0)
			avgRating = 0.0;
		if (totalRatings == null)
			totalRatings = 0L;

		List<Course> courses = courseRepo.findByTeacherTeacherIdAndStatusNot(teacherId, CourseStatus.DELETED);

		if (courses == null)
			courses = List.of();

		long totalCourses = courses.size();

		long publishedCourses = courses.stream().filter(c -> c.getStatus() == CourseStatus.PUBLISHED).count();

		// one grouped count instead of loading every enrollment of every course
		Map<Integer, Long> courseStudentCount = new HashMap<>();
		for (Course c : courses) {
			courseStudentCount.put(c.getCourseId(), 0L);
		}
		for (Object[] row : enrollmentRepo.countEnrollmentsPerCourseByTeacher(teacherId)) {
			courseStudentCount.put((Integer) row[0], ((Number) row[1]).longValue());
		}

		ChatUser chatUser = chatUserRepo.findByRefIdAndType(teacherId, UserType.TEACHER).orElse(null);

		List<TeacherNotes> notes = notesRepo.findByTeacherTeacherId(teacherId);

		model.addAttribute("notes", notes);
		model.addAttribute("chatUser", chatUser);
		model.addAttribute("teacher", teacher);
		model.addAttribute("profile", profile);
		model.addAttribute("feedbacks", feedbacks != null ? feedbacks : List.of());
		model.addAttribute("avgRating", avgRating);
		model.addAttribute("totalRatings", totalRatings);
		model.addAttribute("courses", courses);
		model.addAttribute("totalCourses", totalCourses);
		model.addAttribute("publishedCourses", publishedCourses);
		model.addAttribute("courseStudentCount", courseStudentCount);

		model.addAttribute("username", session.getAttribute("adminUsername"));

		return "admin-instructor-view";
	}

	@PostMapping("/admin/delete-note")
	public String deleteNote(@RequestParam Integer noteId, @RequestParam Integer teacherId, RedirectAttributes ra) {

		notesRepo.deleteById(noteId);

		ra.addFlashAttribute("msg", "Note deleted successfully");

		return "redirect:/admin-instructor-view/" + teacherId;
	}

	@PostMapping("/manage-instructor/status/{id}")
	public String updateTeacherStatus(@PathVariable Integer id, @RequestParam TeacherStatus status,
			@RequestParam(required = false) String returnTo, RedirectAttributes ra) {

		Teacher teacher = teacherRepo.findById(id).orElse(null);

		if (teacher == null) {
			return "redirect:/manage-teachers";
		}

		teacher.setStatus(status);
		teacherRepo.save(teacher);

		String name = teacher.getFirstname() + " " + teacher.getLastname();

		ra.addFlashAttribute("statusMessage", name + " is now " + status.name());
		ra.addFlashAttribute("highlightId", id);

		return "redirect:" + Pager.safeReturn(returnTo, "/manage-teachers");
	}

	@GetMapping("/admin-logout")
	public String adminLogout(HttpSession session) {
		session.invalidate();
		return "redirect:/admin-login";
	}

	@GetMapping("/admin-student-dashboard")
	public String studentDashboard(@RequestParam Integer id, Model model) {

		Student student = studentRepo.findById(id).orElse(null);

		if (student == null) {
			// the dashboard template needs a student; go back to the list instead of crashing
			return "redirect:/manage-students";
		}

		List<InternshipApplication> apps = applicationRepo.findByStudent_Studid(id);

		long totalInternships = apps.size();

		long completedInternships = apps.stream().filter(a -> a.getStatus().name().equals("SELECTED")).count();

		long acceptedInternships = apps.stream().filter(a -> a.getStatus().name().equals("ACCEPTED")).count();

		List<Enrollment> enrollments = enrollmentRepo.findByStudentStudid(id);

		Map<Integer, Long> courseDurationMap = new HashMap<>();

		for (Enrollment e : enrollments) {

			if (e.getCompletedAt() != null && e.getEnrolledAt() != null) {

				long days = ChronoUnit.DAYS.between(e.getEnrolledAt(), e.getCompletedAt());

				courseDurationMap.put(e.getCourse().getCourseId(), days);
			}
		}

		model.addAttribute("enrollments", enrollments);
		model.addAttribute("courseDurationMap", courseDurationMap);
		long enrolledCourses = enrollments.size();

		long completedCourses = enrollments.stream().filter(e -> e.getCompletedAt() != null).count();

		List<CourseCertificate> certificates = certificateRepo.findByStudentStudid(id);

		long certificateCount = certificates.size();

		// ===== MODEL =====
		model.addAttribute("student", student);
		model.addAttribute("applications", apps);

		model.addAttribute("totalInternships", totalInternships);
		model.addAttribute("completedInternships", completedInternships);
		model.addAttribute("acceptedInternships", acceptedInternships);

		model.addAttribute("enrolledCourses", enrolledCourses);
		model.addAttribute("completedCourses", completedCourses);
		model.addAttribute("certificateCount", certificateCount);

		return "admin-student-dashboard";
	}

	@GetMapping("/admin/view-profile")
	public String viewUserProfile(@RequestParam Integer userId, Model model) {

		ChatUser user = chatUserRepo.findById(userId).orElse(null);

		if (user == null) {
			return "redirect:/admin-chat";
		}

		if (user.getType() == UserType.STUDENT) {

			Integer studentId = user.getRefId();

			return "redirect:/admin-student-dashboard?id=" + studentId;
		}

		else if (user.getType() == UserType.TEACHER) {

			Integer teacherId = user.getRefId();

			return "redirect:/admin-instructor-view/" + teacherId;
		}

		return "redirect:/admin-chat";
	}
}
