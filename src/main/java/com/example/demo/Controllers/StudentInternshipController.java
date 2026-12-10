package com.example.demo.Controllers;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.Service.EmailService;
import com.example.demo.Service.FileStorageService;
import com.example.demo.entity.InternshipApplication;
import com.example.demo.entity.InternshipTest;
import com.example.demo.entity.InternshipTestAttempt;
import com.example.demo.entity.Internships;
import com.example.demo.entity.QuizQuestion;
import com.example.demo.entity.Student;
import com.example.demo.entity.TestAnswer;
import com.example.demo.enums.ApplicationStatus;
import com.example.demo.enums.QuestionFormat;
import com.example.demo.repository.ApplicationRepository;
import com.example.demo.repository.EnrollmentRepository;
import com.example.demo.repository.InternshipRepository;
import com.example.demo.repository.InternshipTestAttemptRepository;
import com.example.demo.repository.InternshipTestRepository;
import com.example.demo.repository.QuizQuestionRepository;
import com.example.demo.repository.StudentRepository;
import com.example.demo.repository.TestAnswerRepository;

import jakarta.servlet.http.HttpSession;

@Controller
public class StudentInternshipController {

	@Autowired
	private InternshipRepository internshipRepo;

	@Autowired
	private ApplicationRepository applicationRepo;

	@Autowired
	private StudentRepository studentRepo;

	@Autowired
	private EnrollmentRepository enrollmentRepo;

	@Autowired
	private QuizQuestionRepository questionRepo;

	@Autowired
	private InternshipTestAttemptRepository attemptRepo;

	@Autowired
	private InternshipTestRepository testRepo;

	@Autowired
	private TestAnswerRepository answerRepo;

	@Autowired
	private EmailService emailService;

	@Autowired
	private FileStorageService fileStorage;

	@GetMapping("/student-internships")
	public String studentInternships(Model model, HttpSession session) {

		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null) {
			return "redirect:/student-login";
		}

		List<Internships> internships = internshipRepo.findAll();

		List<InternshipApplication> applications = applicationRepo.findByStudent_Studid(studentId);

		Map<Integer, InternshipApplication> appMap = new HashMap<>();

		for (InternshipApplication app : applications) {
			if (app.getInternship() != null) {
				appMap.put(app.getInternship().getId(), app);
			}
		}

		List<String> roles = internships.stream().map(Internships::getRole).filter(r -> r != null && !r.isEmpty())
				.distinct().toList();

		List<String> locations = internships.stream().map(Internships::getLocation)
				.filter(l -> l != null && !l.isEmpty()).distinct().toList();

		model.addAttribute("internships", internships);
		model.addAttribute("appMap", appMap);
		model.addAttribute("roles", roles);
		model.addAttribute("locations", locations);

		return "student-internships";
	}

	@GetMapping("/student-internship-detail")
	public String internshipDetail(@RequestParam(required = false) Integer id, Model model, HttpSession session) {

		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null)
			return "redirect:/student-login";

		if (id == null)
			return "redirect:/student-internships";

		Student student = studentRepo.findById(studentId).orElse(null);

		Internships internship = internshipRepo.findById(id).orElse(null);

		if (internship == null) {
			return "redirect:/student-internships";
		}
		InternshipApplication application = applicationRepo.findByStudent_StudidAndInternship_Id(studentId, id)
				.orElse(null);

		InternshipTestAttempt attempt = attemptRepo.findByStudentStudidAndInternshipId(studentId, id);

		InternshipTest test = testRepo.findByInternshipId(id);

		model.addAttribute("loggedStudent", student);
		model.addAttribute("testAttempt", attempt);
		model.addAttribute("internship", internship);
		model.addAttribute("test", test);
		model.addAttribute("app", application);

		return "student-internship-detail";
	}

	@PostMapping("/student/apply")
	public String applyInternship(@RequestParam Integer internshipId, @RequestParam String fullName,
			@RequestParam String email, @RequestParam String phone, @RequestParam(required = false) String coverLetter,
			@RequestParam(required = false) MultipartFile resume, RedirectAttributes redirectAttributes,
			HttpSession session) {

		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null) {
			return "redirect:/student-login";
		}

		Internships internship = internshipRepo.findById(internshipId).orElse(null);
		if (internship == null) {
			redirectAttributes.addFlashAttribute("error", "Internship not found.");
			return "redirect:/student-internships";
		}

		Student student = studentRepo.findById(studentId).orElse(null);
		if (student == null) {
			return "redirect:/student-login";
		}

		// already applied
		if (applicationRepo.existsByStudent_StudidAndInternship_Id(studentId, internshipId)) {
			redirectAttributes.addFlashAttribute("error", "Already applied.");
			return "redirect:/student-internship-detail?id=" + internshipId;
		}

		// course eligibility
		if (internship.getRequiredCourse() != null) {

			List<Integer> completedCourses = enrollmentRepo.findCompletedCourses(studentId);

			if (completedCourses == null
					|| !completedCourses.contains(internship.getRequiredCourse().getCourseId())) {
				redirectAttributes.addFlashAttribute("error", "Complete required course first.");
				return "redirect:/student-internship-detail?id=" + internshipId;
			}
		}

		InternshipApplication app = new InternshipApplication();

		app.setStudent(student);
		app.setInternship(internship);
		app.setStatus(ApplicationStatus.APPLIED);

		app.setFullName(fullName);
		app.setEmail(email);
		app.setPhone(phone);
		app.setCoverLetter(coverLetter);

		if (resume != null && !resume.isEmpty()) {
			try {
				String url = fileStorage.store(resume, "resumes/" + studentId, FileStorageService.Kind.DOCUMENT);
				app.setResumeUrl(url);
			} catch (IllegalArgumentException e) {
				redirectAttributes.addFlashAttribute("error", e.getMessage());
				return "redirect:/student-internship-detail?id=" + internshipId;
			} catch (IOException e) {
				redirectAttributes.addFlashAttribute("error", "Could not upload resume. Please try again.");
				return "redirect:/student-internship-detail?id=" + internshipId;
			}
		}

		applicationRepo.save(app);

		redirectAttributes.addFlashAttribute("success", "Applied Successfully 🚀");

		return "redirect:/student-internship-detail?id=" + internshipId;
	}

	/**
	 * Statuses from which a student may take the test: ACCEPTED (admin accepted the
	 * application), TEST_PENDING (already opened the test), or FAILED/TEST_SUBMITTED
	 * when the admin granted a re-attempt.
	 */
	private boolean canTakeTest(InternshipApplication app) {
		if (app == null || app.getStatus() == null) {
			return false;
		}
		ApplicationStatus st = app.getStatus();
		if (st == ApplicationStatus.ACCEPTED || st == ApplicationStatus.TEST_PENDING) {
			return true;
		}
		return app.isAllowReattempt() && (st == ApplicationStatus.FAILED || st == ApplicationStatus.TEST_SUBMITTED);
	}

	private static String sessionKey(Integer internshipId) {
		return "testQuestions_" + internshipId;
	}

	/** Reads the question ids that were selected for this student when the test was started. */
	private static List<Integer> sessionQuestionIds(HttpSession session, Integer internshipId) {
		List<Integer> ids = new ArrayList<>();
		Object obj = session.getAttribute(sessionKey(internshipId));
		if (obj instanceof List<?> list) {
			for (Object o : list) {
				if (o instanceof Integer i) {
					ids.add(i);
				}
			}
		}
		return ids;
	}

	@GetMapping("/student/test/start")
	public String startTest(@RequestParam(required = false) Integer internshipId, Model model, HttpSession session,
			RedirectAttributes ra) {

		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null) {
			return "redirect:/student-login";
		}
		if (internshipId == null) {
			return "redirect:/student-internships";
		}

		InternshipApplication app = applicationRepo.findByStudent_StudidAndInternship_Id(studentId, internshipId)
				.orElse(null);

		if (!canTakeTest(app)) {
			ra.addFlashAttribute("error", "🚫 The test is not available for your application.");
			return "redirect:/student-internship-detail?id=" + internshipId;
		}

		InternshipTest test = testRepo.findByInternshipId(internshipId);

		if (test == null || !test.isActive()) {
			ra.addFlashAttribute("error",
					"🚫 No assessment is available for this internship yet.\nPlease contact your mentor or check later.");
			return "redirect:/student-internship-detail?id=" + internshipId;
		}

		// 🔒 Prevent reattempt (unless the admin granted one)
		InternshipTestAttempt existing = attemptRepo.findByStudentStudidAndInternshipId(studentId, internshipId);
		if (existing != null && existing.isSubmitted() && !app.isAllowReattempt()) {
			ra.addFlashAttribute("msg", "⚠️ You have already attempted this test.");
			return "redirect:/student-internship-detail?id=" + internshipId + "&msg=submitted";
		}

		if (app.getStatus() == ApplicationStatus.ACCEPTED) {
			app.setStatus(ApplicationStatus.TEST_PENDING);
			applicationRepo.save(app);
		}

		List<QuizQuestion> allQuestions = questionRepo.findByInternshipId(internshipId);

		if (allQuestions == null || allQuestions.isEmpty()) {

			model.addAttribute("questions", Collections.emptyList());
			model.addAttribute("internshipId", internshipId);
			model.addAttribute("noQuestions", true);

			return "student-test";
		}

		Map<Integer, QuizQuestion> byId = new HashMap<>();
		for (QuizQuestion q : allQuestions) {
			byId.put(q.getQuestionId(), q);
		}

		// 🔐 Reuse the subset chosen at first start (stored as ids in the session)
		List<QuizQuestion> selected = sessionQuestionIds(session, internshipId).stream().map(byId::get)
				.filter(Objects::nonNull).toList();

		if (selected.isEmpty()) {
			List<QuizQuestion> shuffled = new ArrayList<>(allQuestions);
			Collections.shuffle(shuffled);

			int limit = test.getTotalQuestionsToShow();
			if (limit <= 0 || limit > shuffled.size()) {
				limit = shuffled.size();
			}

			selected = new ArrayList<>(shuffled.subList(0, limit));

			List<Integer> ids = new ArrayList<>();
			for (QuizQuestion q : selected) {
				ids.add(q.getQuestionId());
			}
			session.setAttribute(sessionKey(internshipId), ids);
		}

		model.addAttribute("questions", selected);
		model.addAttribute("internshipId", internshipId);
		model.addAttribute("noQuestions", false);

		return "student-test";
	}

	@PostMapping("/student/test/submit")
	@Transactional
	public String submitTest(@RequestParam Integer internshipId, @RequestParam Map<String, String> formData,
			HttpSession session, RedirectAttributes ra) {

		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null) {
			return "redirect:/student-login";
		}

		Student student = studentRepo.findById(studentId).orElse(null);

		if (student == null) {
			return "redirect:/student-login";
		}

		InternshipApplication app = applicationRepo.findByStudent_StudidAndInternship_Id(studentId, internshipId)
				.orElse(null);

		if (!canTakeTest(app)) {
			ra.addFlashAttribute("error", "🚫 The test is not available for your application.");
			return "redirect:/student-internship-detail?id=" + internshipId;
		}

		// Only grade the questions that were actually shown when the test started
		List<Integer> questionIds = sessionQuestionIds(session, internshipId);
		if (questionIds.isEmpty()) {
			ra.addFlashAttribute("error", "⚠️ Your test session has expired or the test was already submitted.");
			return "redirect:/student-internship-detail?id=" + internshipId;
		}

		InternshipTestAttempt existing = attemptRepo.findByStudentStudidAndInternshipId(studentId, internshipId);

		if (existing != null) {
			if (existing.isSubmitted() && !app.isAllowReattempt()) {
				session.removeAttribute(sessionKey(internshipId));
				ra.addFlashAttribute("msg", "⚠️ You have already attempted this test.");
				return "redirect:/student-internship-detail?id=" + internshipId;
			}
			// re-attempt granted (or stale unsubmitted attempt) → replace the old one
			attemptRepo.delete(existing);
			attemptRepo.flush();
		}

		Map<Integer, QuizQuestion> byId = new HashMap<>();
		for (QuizQuestion q : questionRepo.findByInternshipId(internshipId)) {
			byId.put(q.getQuestionId(), q);
		}
		List<QuizQuestion> questions = questionIds.stream().map(byId::get).filter(Objects::nonNull).toList();

		int score = 0;
		int total = 0;

		InternshipTestAttempt attempt = new InternshipTestAttempt();
		attempt.setStudent(student);
		attempt.setInternship(app.getInternship());
		attempt.setApplicationId(app.getId());
		attempt.setSubmitted(false);
		attempt.setPassed(false); // ❗ wait for admin

		attempt = attemptRepo.save(attempt);

		List<TestAnswer> answers = new java.util.ArrayList<>();
		for (QuizQuestion q : questions) {

			int marks = q.getMarks() != null ? q.getMarks() : 0;
			total += marks;

			String value = formData.get("q_" + q.getQuestionId());

			TestAnswer ans = new TestAnswer();
			ans.setAttempt(attempt);
			ans.setQuestion(q);

			if (q.getQuestionFormat() == QuestionFormat.MCQ) {

				ans.setSelectedOption(value);

				if (value != null && value.equals(q.getCorrectOption())) {
					score += marks;
					ans.setIsCorrect(true);
					ans.setAwardedMarks(marks);
				} else {
					ans.setIsCorrect(false);
					ans.setAwardedMarks(0);
				}

			} else {
				// TEXT / CODE → manual check by admin
				ans.setAnswerText(value);
				ans.setIsCorrect(null);
				ans.setAwardedMarks(0);
			}

			answers.add(ans);
		}
		if (!answers.isEmpty()) {
			answerRepo.saveAll(answers);
		}

		double percentage = total > 0 ? (score * 100.0) / total : 0.0;

		app.setAllowReattempt(false);
		app.setStatus(ApplicationStatus.TEST_SUBMITTED);
		applicationRepo.save(app);

		attempt.setScore(score); // only MCQ score
		attempt.setTotalMarks(total);
		attempt.setPassed(false); // ❗ admin will decide
		attempt.setSubmitted(true);
		attempt.setPercentage(percentage);

		attemptRepo.save(attempt);

		session.removeAttribute(sessionKey(internshipId));

		try {
			emailService.sendTestSubmittedMail(app.getEmail(), app.getFullName(), app.getInternship().getTitle());
		} catch (Exception e) {
			// a mail failure must not undo the submission
		}

		ra.addFlashAttribute("success", "✅ Test submitted! Awaiting admin evaluation.");

		return "redirect:/student-internship-detail?id=" + internshipId;
	}
}
