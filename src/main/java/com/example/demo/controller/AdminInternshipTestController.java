package com.example.demo.controller;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.service.EmailService;
import com.example.demo.entity.InternshipApplication;
import com.example.demo.entity.InternshipTest;
import com.example.demo.entity.InternshipTestAttempt;
import com.example.demo.entity.Internships;
import com.example.demo.entity.QuizQuestion;
import com.example.demo.entity.TestAnswer;
import com.example.demo.enums.ApplicationStatus;
import com.example.demo.enums.QuestionFormat;
import com.example.demo.enums.QuizQuestionType;
import com.example.demo.repository.ApplicationRepository;
import com.example.demo.repository.InternshipRepository;
import com.example.demo.repository.InternshipTestAttemptRepository;
import com.example.demo.repository.InternshipTestRepository;
import com.example.demo.repository.QuizQuestionRepository;
import com.example.demo.repository.TestAnswerRepository;

@Controller
public class AdminInternshipTestController {

	private static final Logger log = LoggerFactory.getLogger(AdminInternshipTestController.class);

	@Autowired
	private com.example.demo.service.NotificationService notificationService;

	@Autowired
	private InternshipRepository internshipRepo;

	@Autowired
	private InternshipTestRepository testRepo;

	@Autowired
	private QuizQuestionRepository questionRepo;

	@Autowired
	private InternshipTestAttemptRepository attemptRepo;

	@Autowired
	private ApplicationRepository applicationRepo;

	
	@Autowired
	private TestAnswerRepository answerRepo;
	
	@Autowired
	private EmailService emailService;

	@Autowired
	private PlatformTransactionManager transactionManager;

	
	@GetMapping("/admin-internship-test")
	public String openTest(@RequestParam Integer internshipId, Model model) {

	    Internships internship = internshipRepo.findById(internshipId).orElse(null);

	    if (internship == null) {
	        return "redirect:/manage-internships";
	    }

	   
	    InternshipTest test = testRepo.findByInternshipId(internshipId);


	    List<QuizQuestion> questions = questionRepo.findByInternshipId(internshipId);


	    model.addAttribute("test", test);
	    model.addAttribute("internship", internship);
	    model.addAttribute("questions", questions);

	    return "admin-internship-test";
	}
	@PostMapping("/admin/enable-test")
	@Transactional
	public String enableTest(@RequestParam Integer internshipId,
	                         RedirectAttributes ra) {

	    Internships i = internshipRepo.findById(internshipId).orElse(null);

	    if (i == null) {
	        return "redirect:/manage-internships";
	    }

	 
	    i.setHasTest(true);
	    internshipRepo.save(i);

	  
	    InternshipTest test = testRepo.findByInternshipId(internshipId);

	    if (test == null) {
	        test = new InternshipTest();
	        test.setInternship(i);
	        test.setDurationMinutes(10);
	        test.setPassingMarks(40);
	        test.setTotalQuestionsToShow(5);
	        testRepo.save(test);
	    }

	    ra.addFlashAttribute("msg", "✅ Test created. Now add questions");

	    return "redirect:/admin-internship-test?internshipId=" + internshipId;
	}

	@PostMapping("/admin-internship-test/bulk-save")
	@Transactional
	public String bulkSave(@RequestParam Integer internshipId,
			@RequestParam(required = false) List<String> questionText,
			@RequestParam(required = false) List<String> format, @RequestParam(required = false) List<String> optionA,
			@RequestParam(required = false) List<String> optionB, @RequestParam(required = false) List<String> optionC,
			@RequestParam(required = false) List<String> optionD,
			@RequestParam(required = false) List<String> correctOption, RedirectAttributes ra) {

			if (questionText == null || questionText.isEmpty()) {
			ra.addFlashAttribute("error", "⚠️ Please generate questions before saving");
			return "redirect:/admin-internship-test?internshipId=" + internshipId;
		}

		Internships internship = internshipRepo.findById(internshipId).orElse(null);

		if (internship == null) {
			return "redirect:/manage-internships";
		}

		int position = questionRepo.findByInternshipId(internshipId).size() + 1;

		int mcqIndex = 0;
		List<QuizQuestion> toSave = new java.util.ArrayList<>();

		for (int i = 0; i < questionText.size(); i++) {

			String text = questionText.get(i);

	
			if (text == null || text.trim().isEmpty()) {
				continue;
			}

			QuizQuestion q = new QuizQuestion();
			q.setInternship(internship);
			q.setQuestionText(text.trim());
			q.setMarks(1);
			q.setPosition(position++);
			q.setType(QuizQuestionType.INTERNSHIP);

			String type = getSafe(format, i);

			if ("MCQ".equals(type)) {

				q.setQuestionFormat(QuestionFormat.MCQ);


				q.setOptionA(getSafe(optionA, mcqIndex));
				q.setOptionB(getSafe(optionB, mcqIndex));
				q.setOptionC(getSafe(optionC, mcqIndex));
				q.setOptionD(getSafe(optionD, mcqIndex));
				q.setCorrectOption(getSafe(correctOption, mcqIndex));

				mcqIndex++;

			} else if ("TEXT".equals(type)) {

				q.setQuestionFormat(QuestionFormat.TEXT);

			} else if ("CODE".equals(type)) {

				q.setQuestionFormat(QuestionFormat.CODE);
			}

			toSave.add(q);
		}

		if (!toSave.isEmpty()) {
			questionRepo.saveAll(toSave);
		}

		ra.addFlashAttribute("msg", "Questions Saved Successfully ✅");

		return "redirect:/admin-internship-test?internshipId=" + internshipId;
	}

	private String getSafe(List<String> list, int index) {
		if (list == null || index >= list.size()) {
			return null;
		}
		return list.get(index);
	}

	@PostMapping("/admin-internship-test/add-question")
	public String addQuestion(@RequestParam Integer internshipId, @RequestParam String questionText,
			@RequestParam String format, @RequestParam(required = false) String optionA,
			@RequestParam(required = false) String optionB, @RequestParam(required = false) String optionC,
			@RequestParam(required = false) String optionD, @RequestParam(required = false) String correctOption,
			RedirectAttributes ra) {

		Internships internship = internshipRepo.findById(internshipId).orElse(null);

		if (internship == null) {
			return "redirect:/manage-internships";
		}

		if (questionText == null || questionText.trim().isEmpty()) {
			ra.addFlashAttribute("error", "Question cannot be empty ❌");
			return "redirect:/admin-internship-test?internshipId=" + internshipId;
		}

		QuizQuestion q = new QuizQuestion();

		q.setInternship(internship);
		q.setQuestionText(questionText.trim());
		q.setMarks(1);
		q.setType(QuizQuestionType.INTERNSHIP);

		int position = questionRepo.findByInternshipId(internshipId).size() + 1;
		q.setPosition(position);

		if ("MCQ".equals(format)) {

			if (correctOption == null || correctOption.isEmpty()) {
				ra.addFlashAttribute("error", "Correct option required for MCQ ❌");
				return "redirect:/admin-internship-test?internshipId=" + internshipId;
			}

			q.setQuestionFormat(QuestionFormat.MCQ);
			q.setOptionA(optionA);
			q.setOptionB(optionB);
			q.setOptionC(optionC);
			q.setOptionD(optionD);
			q.setCorrectOption(correctOption);

		} else if ("TEXT".equals(format)) {

			q.setQuestionFormat(QuestionFormat.TEXT);
			q.setCorrectOption(null); // explicit safe

		} else if ("CODE".equals(format)) {

			q.setQuestionFormat(QuestionFormat.CODE);
			q.setCorrectOption(null); // explicit safe
		}
		questionRepo.save(q);

		ra.addFlashAttribute("msg", "Question Added ✅");

		return "redirect:/admin-internship-test?internshipId=" + internshipId;
	}

	@PostMapping("/admin-internship-test/delete")
	public String deleteQuestion(@RequestParam Integer questionId, @RequestParam Integer internshipId,
			RedirectAttributes ra) {

		if (!questionRepo.existsById(questionId)) {
			ra.addFlashAttribute("error", "Question not found ❌");
			return "redirect:/admin-internship-test?internshipId=" + internshipId;
		}

		// Students' submitted answers reference this question: deleting it would break their results
		if (answerRepo.existsByQuestion_QuestionId(questionId)) {
			ra.addFlashAttribute("error",
					"This question has already been answered by students and cannot be deleted ❌");
			return "redirect:/admin-internship-test?internshipId=" + internshipId;
		}

		questionRepo.deleteById(questionId);

		ra.addFlashAttribute("msg", "Question Deleted 🗑️");

		return "redirect:/admin-internship-test?internshipId=" + internshipId;
	}

	@PostMapping("/admin-internship-test/update")
	public String updateTest(@RequestParam Integer internshipId, @RequestParam int duration,
			@RequestParam int passingMarks, @RequestParam int totalQuestions, RedirectAttributes ra) {

		InternshipTest test = testRepo.findByInternshipId(internshipId);

		if (test == null) {
			ra.addFlashAttribute("error", "Test not found ❌");
			return "redirect:/manage-internships";
		}

		test.setDurationMinutes(duration);
		test.setPassingMarks(passingMarks);
		test.setTotalQuestionsToShow(totalQuestions);

		testRepo.save(test);

		ra.addFlashAttribute("msg", "Test Updated ✅");

		return "redirect:/admin-internship-test?internshipId=" + internshipId;
	}

	@PostMapping("/admin-internship-test/confirm")
	public String confirmTest(@RequestParam Integer internshipId, RedirectAttributes ra) {

		InternshipTest test = testRepo.findByInternshipId(internshipId);

		if (test == null) {
			ra.addFlashAttribute("error", "Test not found ❌");
			return "redirect:/admin-internship-test?internshipId=" + internshipId;
		}

		test.setActive(true);
		testRepo.save(test);

		ra.addFlashAttribute("msg", "✅ Test is now LIVE for students");

		return "redirect:/admin-internship-test?internshipId=" + internshipId;
	}

	@GetMapping("/admin-test-results")
	public String testResults(@RequestParam Integer internshipId, Model model) {

		List<InternshipTestAttempt> attempts = attemptRepo.findByInternship_Id(internshipId);

		model.addAttribute("attempts", attempts);
		// attempts whose application is still TEST_SUBMITTED have not been evaluated yet
		model.addAttribute("pendingAppIds", applicationRepo
				.findByInternship_IdAndStatusIn(internshipId, List.of(ApplicationStatus.TEST_SUBMITTED)).stream()
				.map(InternshipApplication::getId).collect(java.util.stream.Collectors.toSet()));
		model.addAttribute("internshipId", internshipId);

		return "admin-test-results";
	}

	@PostMapping("/admin-test-result/update")
	public String updateTestResult(@RequestParam Integer attemptId, @RequestParam Integer internshipId) {

		InternshipTestAttempt attempt = attemptRepo.findById(attemptId).orElse(null);

		if (attempt == null) {
			return "redirect:/admin-test-results?internshipId=" + internshipId;
		}

	
		InternshipApplication app = applicationRepo
				.findByStudent_StudidAndInternship_Id(attempt.getStudent().getStudid(), internshipId).orElse(null);

		if (app == null) {
			return "redirect:/admin-test-results?internshipId=" + internshipId;
		}


		if (attempt.isPassed()) {
			app.setStatus(ApplicationStatus.PASSED);
		} else {
			app.setStatus(ApplicationStatus.FAILED);
		}

		applicationRepo.save(app);
		notificationService.applicationStatusChanged(app);

		return "redirect:/admin-test-results?internshipId=" + internshipId;
	}

	@PostMapping("/admin/allow-reattempt")
	public String allowReattempt(@RequestParam Integer studentId, @RequestParam Integer internshipId) {

		InternshipApplication app = applicationRepo.findByStudent_StudidAndInternship_Id(studentId, internshipId)
				.orElse(null);

		if (app != null) {
			app.setAllowReattempt(true);
			app.setStatus(ApplicationStatus.FAILED); // keep failed, just allow retry
			applicationRepo.save(app);
			notificationService.applicationStatusChanged(app);
		}

		return "redirect:/admin-test-results?internshipId=" + internshipId;
	}
	
	@GetMapping("/admin-evaluate-test")
	public String evaluateTest(@RequestParam Integer attemptId, Model model) {

	    InternshipTestAttempt attempt = attemptRepo.findById(attemptId).orElse(null);

	    if (attempt == null) return "redirect:/manage-internships";

	    List<TestAnswer> answers = answerRepo.findByAttempt_Id(attemptId);

	    InternshipTest test = testRepo.findByInternshipId(
	            attempt.getInternship().getId()
	    );
	    
	    model.addAttribute("attempt", attempt);
	    model.addAttribute("answers", answers);
	    model.addAttribute("test", test);
	    return "admin-evaluate-test";
	}
	
	@PostMapping("/admin-evaluate-answer")
	public String evaluateAnswer(@RequestParam Integer answerId,
	                             @RequestParam Boolean correct) {

	    TestAnswer ans = answerRepo.findById(answerId).orElse(null);

	    if (ans == null || ans.getAttempt() == null) {
	        return "redirect:/manage-internships";
	    }

	    ans.setIsCorrect(correct);

	    if (Boolean.TRUE.equals(correct) && ans.getQuestion() != null) {
	        ans.setAwardedMarks(ans.getQuestion().getMarks());
	    } else {
	        ans.setAwardedMarks(0);
	    }

	    answerRepo.save(ans);

	    return "redirect:/admin-evaluate-test?attemptId=" + ans.getAttempt().getId();
	}
	@PostMapping("/admin-finalize-score")
	public String finalizeScore(@RequestParam Integer attemptId, RedirectAttributes ra) {

	    InternshipTestAttempt attempt = attemptRepo.findById(attemptId).orElse(null);

	    if (attempt == null || attempt.getInternship() == null) {
	        ra.addFlashAttribute("error", "Test attempt not found");
	        return "redirect:/manage-internships";
	    }

	    Integer internshipId = attempt.getInternship().getId();
	    InternshipTest test = testRepo.findByInternshipId(internshipId);

	    if (test == null) {
	        ra.addFlashAttribute("error", "Test not found for this internship");
	        return "redirect:/admin-test-results?internshipId=" + internshipId;
	    }

	    // all DB writes in one transaction; mails are sent only after it committed
	    InternshipApplication app = new TransactionTemplate(transactionManager).execute(status -> {

	        List<TestAnswer> answers = answerRepo.findByAttempt_Id(attemptId);

	        int total = 0;
	        int score = 0;

	        for (TestAnswer a : answers) {
	            if (a.getQuestion() != null && a.getQuestion().getMarks() != null) {
	                total += a.getQuestion().getMarks();
	            }
	            if (a.getAwardedMarks() != null) {
	                score += a.getAwardedMarks();
	            }
	        }

	        if (total == 0) total = 1;

	        double percentage = (score * 100.0) / total;

	        attempt.setScore(score);
	        attempt.setTotalMarks(total);
	        attempt.setPercentage(percentage);
	        attempt.setPassed(percentage >= test.getPassingMarks());

	        attemptRepo.save(attempt);

	        InternshipApplication application = applicationRepo
	                .findByStudent_StudidAndInternship_Id(attempt.getStudent().getStudid(), internshipId)
	                .orElse(null);

	        if (application != null) {
	            application.setStatus(attempt.isPassed() ? ApplicationStatus.PASSED : ApplicationStatus.FAILED);
	            applicationRepo.save(application);
	        }
	        return application;
	    });

	    if (app != null) {
	        try {
	            if (attempt.isPassed()) {
	                emailService.sendTestPassedMail(app.getEmail(), app.getFullName(), app.getInternship().getTitle());
	            } else {
	                emailService.sendTestFailedMail(app.getEmail(), app.getFullName(), app.getInternship().getTitle());
	            }
	        } catch (RuntimeException e) {
	            log.warn("Result mail failed for application {}: {}", app.getId(), e.getMessage());
	        }
	        ra.addFlashAttribute("msg", "Evaluation completed successfully");
	    }
	    return "redirect:/admin-test-results?internshipId=" + internshipId;
	}
}
