package com.example.demo.Controllers;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.entity.Course;
import com.example.demo.entity.CourseModule;
import com.example.demo.entity.Lesson;
import com.example.demo.entity.Quiz;
import com.example.demo.enums.LessonType;
import com.example.demo.repository.CourseModuleRepository;
import com.example.demo.repository.LessonRepository;
import com.example.demo.repository.QuizRepository;

import jakarta.servlet.http.HttpSession;

@Controller
public class LessonController {

	@Autowired
	private LessonRepository lessonRepo;

	@Autowired
	private CourseModuleRepository moduleRepo;

	@Autowired
	private QuizRepository quizRepo;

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

	/** Makes sure a QUIZ lesson always has its Quiz row, so lesson.getQuiz() is never null for it. */
	private void ensureQuiz(Lesson lesson) {
		if (lesson.getType() != LessonType.QUIZ) {
			return;
		}
		Quiz quiz = lesson.getQuiz();
		if (quiz == null) {
			quiz = quizRepo.findByLessonLessonId(lesson.getLessonId());
		}
		if (quiz == null) {
			quiz = new Quiz();
			quiz.setLesson(lesson);
			quiz.setTimeLimit(10); // default
			quiz = quizRepo.save(quiz);
		}
		lesson.setQuiz(quiz);
	}

	/*
	 * =============================== ADD LESSON ===============================
	 */
	@PostMapping("/teacher/lesson/add")
	public String addLesson(@RequestParam Integer moduleId, @RequestParam(required = false) String title,
			@RequestParam(required = false) LessonType type, RedirectAttributes ra, HttpSession session) {
		CourseModule module = moduleRepo.findById(moduleId).orElse(null);
		if (module == null || !ownsCourse(module.getCourse(), session)) {
			return "redirect:/teacher-course";
		}

		Lesson lesson = new Lesson();
		lesson.setModule(module);
		lesson.setTitle(title != null ? title : "");
		lesson.setType(type != null ? type : LessonType.VIDEO);
		lesson.setFreePreview(false);

		int position = (int) lessonRepo.countByModuleModuleId(moduleId) + 1;
		lesson.setPosition(position);

		lesson = lessonRepo.save(lesson);

		// CREATE QUIZ IF TYPE = QUIZ
		ensureQuiz(lesson);

		ra.addFlashAttribute("success", "Lesson added");

		return "redirect:/teacher-creates-course?courseId=" + module.getCourse().getCourseId() + "&openModule="
				+ module.getModuleId() + "#module-" + module.getModuleId();
	}

	/*
	 * =============================== UPDATE LESSON TITLE / TYPE
	 * ===============================
	 */
	@PostMapping("/teacher/lesson/update")
	public String updateLesson(@RequestParam Integer lessonId, @RequestParam(required = false) String title,
			@RequestParam(required = false) LessonType type, RedirectAttributes ra, HttpSession session) {
		Lesson lesson = ownedLesson(lessonId, session);
		if (lesson == null) {
			return "redirect:/teacher-course";
		}

		if (title != null) {
			lesson.setTitle(title);
		}

		if (type != null) {
			lesson.setType(type);
		}

		lesson = lessonRepo.save(lesson);

		// switching a lesson to QUIZ must create its Quiz if it does not exist yet
		ensureQuiz(lesson);

		ra.addFlashAttribute("success", "Lesson updated");

		return "redirect:/teacher-creates-course?courseId=" + lesson.getModule().getCourse().getCourseId()
				+ "&openModule=" + lesson.getModule().getModuleId() + "&openLesson=" + lesson.getLessonId() + "#lesson-"
				+ lesson.getLessonId();

	}

	/*
	 * =============================== DELETE LESSON ===============================
	 */
	@PostMapping("/teacher/lesson/delete")
	public String deleteLesson(@RequestParam Integer lessonId, RedirectAttributes ra, HttpSession session) {

		Lesson lesson = ownedLesson(lessonId, session);
		if (lesson == null) {
			return "redirect:/teacher-course";
		}

		Integer courseId = lesson.getModule().getCourse().getCourseId();
		Integer moduleId = lesson.getModule().getModuleId(); // capture BEFORE delete

		try {
			lessonRepo.delete(lesson);
			ra.addFlashAttribute("success", "Lesson deleted successfully");
		} catch (DataIntegrityViolationException e) {
			ra.addFlashAttribute("error", "Cannot delete lesson. Students have already started this lesson.");
		}

		return "redirect:/teacher-creates-course?courseId=" + courseId + "&openModule=" + moduleId + "#module-"
				+ moduleId;
	}
}
