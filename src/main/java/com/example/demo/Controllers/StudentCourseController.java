package com.example.demo.Controllers;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.hibernate.Hibernate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.entity.ChatUser;
import com.example.demo.entity.Course;
import com.example.demo.entity.CourseFeedback;
import com.example.demo.entity.Enrollment;
import com.example.demo.entity.Lesson;
import com.example.demo.entity.LessonProgress;
import com.example.demo.entity.Quiz;
import com.example.demo.entity.QuizQuestion;
import com.example.demo.entity.Student;
import com.example.demo.enums.CourseStatus;
import com.example.demo.enums.EnrollmentStatus;
import com.example.demo.enums.LessonType;
import com.example.demo.enums.UserType;
import com.example.demo.repository.ChatUserRepository;
import com.example.demo.repository.CourseFeedbackRepository;
import com.example.demo.repository.CourseRepository;
import com.example.demo.repository.EnrollmentRepository;
import com.example.demo.repository.InstructorFeedbackRepository;
import com.example.demo.repository.LessonProgressRepository;
import com.example.demo.repository.LessonRepository;
import com.example.demo.repository.QuizQuestionRepository;
import com.example.demo.repository.StudentRepository;

import jakarta.servlet.http.HttpSession;

@Controller
public class StudentCourseController {

	@Autowired
	private CourseRepository courseRepo;

	@Autowired
	private EnrollmentRepository enrollmentRepo;

	@Autowired
	private LessonProgressRepository lessonProgressRepo;

	@Autowired
	private LessonRepository lessonRepo;

	@Autowired
	private QuizQuestionRepository quizQuestionRepo;

	@Autowired
	private StudentRepository studentRepo;

	@Autowired
	private CourseFeedbackRepository feedbackRepo;

	@Autowired
	private InstructorFeedbackRepository instructorFeedbackRepo;
	
	@Autowired
	private ChatUserRepository chatUserRepo;

	@GetMapping("/student-course")
	public String exploreCourse(Model model, HttpSession session) {
		Integer studentId = (Integer) session.getAttribute("studentId");

		List<Course> courses = courseRepo.findByStatus(CourseStatus.PUBLISHED);

		if (studentId != null) {

			// get completed course ids
			List<Integer> completedCourseIds = enrollmentRepo.findCompletedCourses(studentId);

			// remove completed courses
			courses = courses.stream().filter(c -> !completedCourseIds.contains(c.getCourseId())).toList();
		}

		Map<Integer, Double> avgRatings = new HashMap<>();
		Map<Integer, Long> reviewCounts = new HashMap<>();

		Map<Integer, Double> instructorAvgRating = new HashMap<>();
		Map<Integer, Long> instructorRatingCount = new HashMap<>();

		if (!courses.isEmpty()) {
			List<Integer> courseIds = courses.stream().map(Course::getCourseId).toList();
			for (Object[] row : feedbackRepo.findRatingStatsByCourseIds(courseIds)) {
				Integer courseId = (Integer) row[0];
				avgRatings.put(courseId, row[1] != null ? ((Number) row[1]).doubleValue() : 0.0);
				reviewCounts.put(courseId, ((Number) row[2]).longValue());
			}

			java.util.Set<Integer> teacherIds = new java.util.HashSet<>();
			for (Course course : courses) {
				teacherIds.add(course.getTeacher().getTeacherId());
			}
			for (Object[] row : instructorFeedbackRepo.findRatingStatsByTeacherIds(teacherIds)) {
				Integer teacherId = (Integer) row[0];
				instructorAvgRating.put(teacherId, row[1] != null ? ((Number) row[1]).doubleValue() : 0.0);
				instructorRatingCount.put(teacherId, ((Number) row[2]).longValue());
			}

			for (Course course : courses) {
				avgRatings.putIfAbsent(course.getCourseId(), 0.0);
				reviewCounts.putIfAbsent(course.getCourseId(), 0L);
				Integer teacherId = course.getTeacher().getTeacherId();
				instructorAvgRating.putIfAbsent(teacherId, 0.0);
				instructorRatingCount.putIfAbsent(teacherId, 0L);
			}
		}

		model.addAttribute("instructorAvgRating", instructorAvgRating);
		model.addAttribute("instructorRatingCount", instructorRatingCount);
		model.addAttribute("courses", courses);
		model.addAttribute("avgRatings", avgRatings);
		model.addAttribute("reviewCounts", reviewCounts);

		return "student-course";
	}

	// read-only transaction: the lazy collections used below (and by the page) load inside it
	@Transactional(readOnly = true)
	@GetMapping("/student-course-details")
	public String viewCourse(@RequestParam(required = false) Integer courseId, Model model, HttpSession session) {
		if (courseId == null) {
			return "redirect:/student-course";
		}
		Course course = courseRepo.findPublishedCourseForStudent(courseId, CourseStatus.PUBLISHED);

		if (course == null) {
			return "redirect:/student-course";
		}

		Hibernate.initialize(course.getHighlights()); // shown on the page

		Integer studentId = (Integer) session.getAttribute("studentId");
		Integer teacherId = course.getTeacher().getTeacherId();

		double instructorAvg = instructorFeedbackRepo.getAverageRating(teacherId);

		long instructorCount = instructorFeedbackRepo.getTotalRatings(teacherId);

		boolean enrolled = false;
		boolean courseCompleted = false;
		boolean feedbackGiven = false;

		if (studentId != null) {
			feedbackGiven = feedbackRepo.existsByCourseCourseIdAndStudentStudid(course.getCourseId(), studentId);
		}

		if (studentId != null) {
			enrolled = enrollmentRepo.existsByStudentStudidAndCourseCourseId(studentId, courseId);

			if (enrolled) {
				long completedLessons = lessonProgressRepo
						.countByStudentStudidAndLessonModuleCourseCourseIdAndCompletedTrue(studentId, courseId);

				long totalLessons = course.getModules().stream().mapToLong(m -> m.getLessons().size()).sum();

				courseCompleted = totalLessons > 0 && completedLessons == totalLessons;
			}
		}

		Lesson previewLesson = course.getModules().stream().flatMap(m -> m.getLessons().stream())
				.filter(Lesson::isFreePreview).findFirst().orElse(null);

		List<CourseFeedback> feedbacks = feedbackRepo.findByCourseCourseId(courseId);

		double avgRating = feedbacks.stream().mapToInt(CourseFeedback::getRating).average().orElse(0.0);

		ChatUser teacherUser = chatUserRepo
			    .findByRefIdAndType(course.getTeacher().getTeacherId(), UserType.TEACHER)
			    .orElseGet(() -> {
			        ChatUser u = new ChatUser();
			        u.setRefId(course.getTeacher().getTeacherId());
			        u.setType(UserType.TEACHER);
			        return chatUserRepo.save(u);
			    });

			model.addAttribute("teacherChatUser", teacherUser);
			
			
		model.addAttribute("instructorAvgRating", instructorAvg);
		model.addAttribute("instructorRatingCount", instructorCount);
		model.addAttribute("feedbacks", feedbacks);
		model.addAttribute("avgRating", avgRating);
		model.addAttribute("feedbackGiven", feedbackGiven);
		model.addAttribute("course", course);
		model.addAttribute("previewLesson", previewLesson);
		model.addAttribute("enrolled", enrolled);
		model.addAttribute("studentCount", enrollmentRepo.countByCourseCourseId(courseId));
		model.addAttribute("courseCompleted", courseCompleted);

		return "student-course-details";
	}

	@PostMapping("/student-enroll")
	public String confirmEnrollment(@RequestParam Integer courseId, RedirectAttributes ra, HttpSession session) {
		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null) {
			return "redirect:/student-login";
		}

		Student student = studentRepo.findById(studentId).orElse(null);
		if (student == null) {
			return "redirect:/student-login";
		}

		Optional<Enrollment> existingOpt = enrollmentRepo.findByStudentStudidAndCourseCourseId(studentId, courseId);

		if (existingOpt.isPresent()) {
			Enrollment existing = existingOpt.get();

			if (existing.getStatus() == EnrollmentStatus.SUSPENDED) {
				ra.addFlashAttribute("error", "Your enrollment is suspended");
				return "redirect:/student-course-details?courseId=" + courseId;
			}

			if (existing.getStatus() == EnrollmentStatus.BLOCKED) {
				ra.addFlashAttribute("error", "You are blocked from this course");
				return "redirect:/student-course-details?courseId=" + courseId;
			}

			// already enrolled -> just continue learning
			return "redirect:/student-course-player/" + courseId;
		}

		Course course = courseRepo.findById(courseId).orElse(null);
		if (course == null || course.getStatus() != CourseStatus.PUBLISHED) {
			ra.addFlashAttribute("error", "This course is not available for enrollment");
			return "redirect:/student-course";
		}

		// Note: paid courses currently enroll directly (no payment gateway yet). A real
		// payment step would go here, before the enrollment is created, for paid courses.

		Enrollment e = new Enrollment();
		e.setStudent(student);
		e.setCourse(course);
		try {
			enrollmentRepo.save(e);
		} catch (DataIntegrityViolationException ex) {
			// concurrent double-click: the other request already created the enrollment
		}

		ra.addFlashAttribute("success", "Enrolled successfully!");

		return "redirect:/student-course-player/" + courseId;
	}

	/** Enrollment exists and is not suspended/blocked. */
	private boolean hasActiveEnrollment(Integer studentId, Integer courseId) {
		return enrollmentRepo.findByStudentStudidAndCourseCourseId(studentId, courseId)
				.map(en -> en.getStatus() == null || en.getStatus() == EnrollmentStatus.ACTIVE).orElse(false);
	}

	/** Pass mark for lesson quizzes, in percent. */
	private static final int QUIZ_PASS_PERCENT = 50;

	private void markLessonCompleted(Student student, Lesson lesson) {
		if (!lessonProgressRepo.existsByStudentStudidAndLessonLessonId(student.getStudid(), lesson.getLessonId())) {
			LessonProgress lp = new LessonProgress();
			lp.setStudent(student);
			lp.setLesson(lesson);
			lp.setCompleted(true);
			lp.setCompletedAt(LocalDateTime.now());
			lessonProgressRepo.save(lp);
		}
	}

	// read-only transaction: the lazy collections used below (and by the page) load inside it
	@Transactional(readOnly = true)
	@GetMapping("/student-course-player/{courseId}")
	public String openCoursePlayer(@PathVariable Integer courseId, @RequestParam(required = false) Integer lessonId,
			@RequestParam(required = false) Boolean certError, Model model, HttpSession session) {
		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null) {
			return "redirect:/student-login";
		}

		// 🔒 enrollment check (suspended / blocked enrollments cannot open the player)
		if (!hasActiveEnrollment(studentId, courseId)) {
			return "redirect:/student-course-details?courseId=" + courseId;
		}

		Course course = courseRepo.findById(courseId).orElse(null);
		if (course == null) {
			return "redirect:/student-learning";
		}

		// 🔍 resolve current lesson
		Lesson currentLesson = (lessonId != null)
				? course.getModules().stream().flatMap(m -> m.getLessons().stream())
						.filter(l -> l.getLessonId().equals(lessonId)).findFirst().orElse(null)
				: course.getModules().stream().flatMap(m -> m.getLessons().stream()).findFirst().orElse(null);

		// 🔴 EMPTY COURSE (no lessons at all)
		if (currentLesson == null) {
			model.addAttribute("course", course);
			model.addAttribute("noLessons", true);
			model.addAttribute("progressPercent", 0);
			model.addAttribute("completedLessonIds", List.of());
			model.addAttribute("courseCompleted", false);
			return "student-course-player";
		}

		// 📊 progress calculation
		long completedLessons = lessonProgressRepo
				.countByStudentStudidAndLessonModuleCourseCourseIdAndCompletedTrue(studentId, courseId);

		long totalLessons = course.getModules().stream().mapToLong(m -> m.getLessons().size()).sum();

		int progressPercent = totalLessons == 0 ? 0 : (int) ((completedLessons * 100) / totalLessons);

		List<Integer> completedLessonIds = lessonProgressRepo.findCompletedLessonIds(studentId, courseId);

		// 🧠 quiz questions
		if (currentLesson.getType() == LessonType.QUIZ) {
			model.addAttribute("questions", currentLesson.getQuiz() != null
					? quizQuestionRepo.findByQuizQuizIdOrderByPosition(currentLesson.getQuiz().getQuizId())
					: List.of());
		}

		if (totalLessons > 0 && completedLessons == totalLessons) {

			Enrollment enrollment = enrollmentRepo.findByStudentStudidAndCourseCourseId(studentId, courseId)
					.orElse(null);

			if (enrollment != null && enrollment.getCompletedAt() == null) {
				enrollment.setCompletedAt(LocalDateTime.now());
				enrollmentRepo.save(enrollment);
			}
		}

		if (Boolean.TRUE.equals(certError)) {
			model.addAttribute("certificateError", "🎓 Certificate is currently not available. Please check later.");
		}
		model.addAttribute("course", course);
		model.addAttribute("avgRating", feedbackRepo.findByCourseCourseId(courseId).stream()
				.mapToInt(CourseFeedback::getRating).average().orElse(0.0));
		model.addAttribute("currentLesson", currentLesson);
		model.addAttribute("noLessons", false);
		model.addAttribute("progressPercent", progressPercent);
		model.addAttribute("completedLessonIds", completedLessonIds);
		model.addAttribute("courseCompleted", progressPercent == 100);

		return "student-course-player";
	}

	@PostMapping("/student/lesson/complete")
	@ResponseBody
	public ResponseEntity<String> completeLesson(@RequestParam(required = false) Integer lessonId,
			HttpSession session) {
		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Please log in again");
		}
		if (lessonId == null) {
			return ResponseEntity.badRequest().body("Missing lesson");
		}

		Student student = studentRepo.findById(studentId).orElse(null);
		Lesson lesson = lessonRepo.findById(lessonId).orElse(null);

		if (student == null) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Please log in again");
		}
		if (lesson == null || lesson.getModule() == null || lesson.getModule().getCourse() == null) {
			return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Lesson not found");
		}

		if (!hasActiveEnrollment(studentId, lesson.getModule().getCourse().getCourseId())) {
			return ResponseEntity.status(HttpStatus.FORBIDDEN).body("You are not enrolled in this course");
		}

		// quizzes are completed by passing them, not by this button
		if (lesson.getType() == LessonType.QUIZ && lesson.getQuiz() != null
				&& quizQuestionRepo.countByQuizQuizId(lesson.getQuiz().getQuizId()) > 0) {
			return ResponseEntity.status(HttpStatus.CONFLICT).body("Submit the quiz to complete this lesson");
		}

		markLessonCompleted(student, lesson);

		return ResponseEntity.ok("ok");
	}

	@PostMapping("/student/quiz/submit")
	public String submitQuiz(@RequestParam(required = false) Integer lessonId,
			@RequestParam Map<String, String> answers, HttpSession session, RedirectAttributes ra) {
		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null) {
			return "redirect:/student-login";
		}
		if (lessonId == null) {
			return "redirect:/student-learning";
		}

		Student student = studentRepo.findById(studentId).orElse(null);
		Lesson lesson = lessonRepo.findById(lessonId).orElse(null);

		if (student == null) {
			return "redirect:/student-login";
		}
		if (lesson == null || lesson.getModule() == null || lesson.getModule().getCourse() == null) {
			return "redirect:/student-learning";
		}

		Integer courseId = lesson.getModule().getCourse().getCourseId();
		String back = "redirect:/student-course-player/" + courseId + "?lessonId=" + lessonId;

		if (!hasActiveEnrollment(studentId, courseId)) {
			return "redirect:/student-course-details?courseId=" + courseId;
		}

		Quiz quiz = lesson.getQuiz();
		List<QuizQuestion> questions = quiz != null
				? quizQuestionRepo.findByQuizQuizIdOrderByPosition(quiz.getQuizId())
				: List.of();

		if (questions.isEmpty()) {
			// nothing to answer -> treat as completed
			markLessonCompleted(student, lesson);
			return back;
		}

		int correct = 0;
		for (QuizQuestion q : questions) {
			String given = answers.get("q_" + q.getQuestionId());
			if (given != null && q.getCorrectOption() != null
					&& q.getCorrectOption().trim().equalsIgnoreCase(given.trim())) {
				correct++;
			}
		}

		int total = questions.size();
		int percent = (int) Math.round(correct * 100.0 / total);
		boolean passed = percent >= QUIZ_PASS_PERCENT;

		ra.addFlashAttribute("quizPassed", passed);
		if (passed) {
			markLessonCompleted(student, lesson);
			ra.addFlashAttribute("quizMessage",
					"You scored " + correct + "/" + total + " (" + percent + "%). Quiz passed - lesson completed!");
		} else {
			ra.addFlashAttribute("quizMessage", "You scored " + correct + "/" + total + " (" + percent
					+ "%). You need at least " + QUIZ_PASS_PERCENT + "% to pass. Please try again.");
		}

		return back;
	}

}
