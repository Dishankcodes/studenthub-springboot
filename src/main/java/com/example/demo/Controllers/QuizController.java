package com.example.demo.Controllers;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.entity.Course;
import com.example.demo.entity.Lesson;
import com.example.demo.entity.Quiz;
import com.example.demo.entity.QuizQuestion;
import com.example.demo.enums.QuestionFormat;
import com.example.demo.enums.QuizQuestionType;
import com.example.demo.repository.LessonRepository;
import com.example.demo.repository.QuizQuestionRepository;
import com.example.demo.repository.QuizRepository;

import jakarta.servlet.http.HttpSession;

@Controller
public class QuizController {

	@Autowired
	private QuizRepository quizRepo;

	@Autowired
	private QuizQuestionRepository questionRepo;

	@Autowired
	private LessonRepository lessonRepo;

	private static boolean ownsCourse(Course course, HttpSession session) {
		Integer teacherId = (Integer) session.getAttribute("teacherId");
		return teacherId != null && course != null && course.getTeacher() != null
				&& teacherId.equals(course.getTeacher().getTeacherId());
	}

	/** Returns the lesson only if its course belongs to the logged-in teacher, otherwise null. */
	private Lesson ownedLesson(Integer lessonId, HttpSession session) {
		if (lessonId == null) {
			return null;
		}
		Lesson lesson = lessonRepo.findById(lessonId).orElse(null);
		if (lesson == null || lesson.getModule() == null || !ownsCourse(lesson.getModule().getCourse(), session)) {
			return null;
		}
		return lesson;
	}

	private static String quizRedirect(Lesson lesson) {
		return "redirect:/teacher-creates-course?courseId=" + lesson.getModule().getCourse().getCourseId()
				+ "&openModule=" + lesson.getModule().getModuleId() + "&openQuiz=" + lesson.getLessonId() + "#quiz-"
				+ lesson.getLessonId();
	}

	/*
	 * =============================== ADD QUESTION (POST) ===============================
	 */
	@PostMapping("/teacher/quiz/question/add")
	public String addQuestion(@RequestParam Integer lessonId, RedirectAttributes ra, HttpSession session) {

		Lesson lesson = ownedLesson(lessonId, session);
		if (lesson == null) {
			return "redirect:/teacher-course";
		}

		Quiz quiz = quizRepo.findByLessonLessonId(lessonId);
		if (quiz == null) {
			quiz = new Quiz();
			quiz.setLesson(lesson);
			quiz.setTimeLimit(10);
			quiz = quizRepo.save(quiz);
		}

		QuizQuestion q = new QuizQuestion();
		q.setQuiz(quiz);
		q.setQuestionText("");
		q.setOptionA("");
		q.setOptionB("");
		q.setOptionC("");
		q.setOptionD("");
		q.setCorrectOption("");
		q.setMarks(1);
		q.setPosition((int) questionRepo.countByQuizQuizId(quiz.getQuizId()) + 1);
		q.setType(QuizQuestionType.COURSE);
		q.setQuestionFormat(QuestionFormat.MCQ);
		q.setCourse(lesson.getModule().getCourse());
		questionRepo.save(q);

		ra.addFlashAttribute("success", "Question added");

		return quizRedirect(lesson);
	}

	/*
	 * =============================== SAVE QUIZ (UPDATE ALL QUESTIONS)
	 * ===============================
	 */
	@PostMapping("/teacher/quiz/question/update")
	public String updateQuiz(@RequestParam Integer lessonId,
			@RequestParam(required = false) List<Integer> questionIds,
			@RequestParam(required = false) List<String> questionTexts,
			@RequestParam(required = false) List<String> optionAs,
			@RequestParam(required = false) List<String> optionBs,
			@RequestParam(required = false) List<String> optionCs,
			@RequestParam(required = false) List<String> optionDs,
			@RequestParam(required = false) List<String> correctOptions, RedirectAttributes ra,
			HttpSession session) {

		Lesson lesson = ownedLesson(lessonId, session);
		if (lesson == null) {
			return "redirect:/teacher-course";
		}

		Quiz quiz = lesson.getQuiz() != null ? lesson.getQuiz() : quizRepo.findByLessonLessonId(lessonId);
		if (questionIds == null || questionIds.isEmpty() || quiz == null) {
			ra.addFlashAttribute("success", "Quiz saved successfully");
			return quizRedirect(lesson);
		}

		int n = questionIds.size();
		if (questionTexts == null || optionAs == null || optionBs == null || optionCs == null || optionDs == null
				|| correctOptions == null || questionTexts.size() < n || optionAs.size() < n || optionBs.size() < n
				|| optionCs.size() < n || optionDs.size() < n || correctOptions.size() < n) {
			ra.addFlashAttribute("error", "Please fill in every question, option and correct answer.");
			return quizRedirect(lesson);
		}

		java.util.Map<Integer, QuizQuestion> questionsById = new java.util.HashMap<>();
		for (QuizQuestion q : questionRepo
				.findAllById(questionIds.stream().filter(java.util.Objects::nonNull).distinct().toList())) {
			questionsById.put(q.getQuestionId(), q);
		}
		java.util.Map<Integer, QuizQuestion> changed = new java.util.LinkedHashMap<>();

		for (int i = 0; i < n; i++) {
			QuizQuestion q = questionIds.get(i) == null ? null : questionsById.get(questionIds.get(i));
			// only questions that belong to this lesson's quiz may be edited
			if (q == null || q.getQuiz() == null || !quiz.getQuizId().equals(q.getQuiz().getQuizId())) {
				continue;
			}
			q.setQuestionText(questionTexts.get(i));
			q.setOptionA(optionAs.get(i));
			q.setOptionB(optionBs.get(i));
			q.setOptionC(optionCs.get(i));
			q.setOptionD(optionDs.get(i));
			q.setCorrectOption(correctOptions.get(i));
			if (q.getType() == null) {
				q.setType(QuizQuestionType.COURSE);
			}

			changed.put(q.getQuestionId(), q);
		}

		if (!changed.isEmpty()) {
			questionRepo.saveAll(changed.values());
		}

		ra.addFlashAttribute("success", "Quiz saved successfully");

		return quizRedirect(lesson);
	}

	/*
	 * =============================== DELETE QUESTION (POST)
	 * ===============================
	 */
	@PostMapping("/teacher/quiz/question/delete")
	public String deleteQuestion(@RequestParam Integer questionId, RedirectAttributes ra, HttpSession session) {

		QuizQuestion q = questionRepo.findById(questionId).orElse(null);
		if (q == null || q.getQuiz() == null || q.getQuiz().getLesson() == null) {
			return "redirect:/teacher-course";
		}

		Lesson lesson = ownedLesson(q.getQuiz().getLesson().getLessonId(), session);
		if (lesson == null) {
			return "redirect:/teacher-course";
		}

		questionRepo.delete(q);
		ra.addFlashAttribute("success", "Question deleted");
		return quizRedirect(lesson);
	}
}
