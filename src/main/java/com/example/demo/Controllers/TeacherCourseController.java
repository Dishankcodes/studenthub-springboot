package com.example.demo.Controllers;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.hibernate.Hibernate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.Service.FileStorageService;
import com.example.demo.entity.Course;
import com.example.demo.entity.CourseHighlight;
import com.example.demo.entity.Teacher;
import com.example.demo.enums.CourseStatus;
import com.example.demo.enums.TeacherStatus;
import com.example.demo.repository.CourseModuleRepository;
import com.example.demo.repository.CourseRepository;
import com.example.demo.repository.EnrollmentRepository;
import com.example.demo.repository.LessonProgressRepository;
import com.example.demo.repository.TeacherRepository;

import jakarta.servlet.http.HttpSession;

@Controller
public class TeacherCourseController {

	@Autowired
	private TeacherRepository teacherRepo;
	@Autowired
	private CourseRepository courseRepo;

	@Autowired
	private LessonProgressRepository progressRepo;
	@Autowired
	private CourseModuleRepository moduleRepo;

	@Autowired
	private FileStorageService fileStorage;

	@Autowired
	private EnrollmentRepository enrollmentRepo;

	private static Integer sessionTeacherId(HttpSession session) {
		return (Integer) session.getAttribute("teacherId");
	}

	private Teacher sessionTeacher(HttpSession session) {
		Integer teacherId = sessionTeacherId(session);
		return teacherId == null ? null : teacherRepo.findById(teacherId).orElse(null);
	}

	/** Returns the course only if it exists and belongs to the given teacher, otherwise null. */
	private Course ownedCourse(Integer courseId, Integer teacherId) {
		if (courseId == null || teacherId == null) {
			return null;
		}
		Course course = courseRepo.findById(courseId).orElse(null);
		if (course == null || course.getTeacher() == null
				|| !teacherId.equals(course.getTeacher().getTeacherId())) {
			return null;
		}
		return course;
	}

	@GetMapping("/teacher-course")
	public String courseManagement(Model model, HttpSession session) {

		Teacher teacher = sessionTeacher(session);
		if (teacher == null) {
			session.invalidate();
			return "redirect:/teacher-auth";
		}

		// ONLY fetch NON-DELETED courses
		List<Course> courses = courseRepo.findByTeacherTeacherIdAndStatusNot(teacher.getTeacherId(),
				CourseStatus.DELETED);

		Map<Integer, Long> enrollmentCounts = new HashMap<>();
		for (Object[] row : enrollmentRepo.countEnrollmentsPerCourseByTeacher(teacher.getTeacherId())) {
			enrollmentCounts.put((Integer) row[0], (Long) row[1]);
		}

		model.addAttribute("courses", courses);
		model.addAttribute("enrollmentCounts", enrollmentCounts);
		model.addAttribute("teacher", teacher);

		return "teacher-courses";
	}

	// read-only transaction: the lazy collections used below (and by the page) load inside it
	@Transactional(readOnly = true)
	@GetMapping("/teacher-creates-course")
	public String createOrEditCourse(@RequestParam(required = false) Integer courseId,
			@RequestParam(required = false) Integer editModule, @RequestParam(required = false) Integer openModule,
			@RequestParam(required = false) Integer openLesson, @RequestParam(required = false) Integer openQuiz,
			Model model, HttpSession session) {

		Course course;

		if (courseId != null) {
			course = ownedCourse(courseId, sessionTeacherId(session));
			if (course == null) {
				return "redirect:/teacher-course";
			}
			// the editor shows highlights and every module with its lessons
			Hibernate.initialize(course.getHighlights());
			course.getModules().forEach(m -> Hibernate.initialize(m.getLessons()));
		} else {
			course = new Course();
		}

		model.addAttribute("course", course);
		model.addAttribute("editModule", editModule);
		model.addAttribute("openModule", openModule);
		model.addAttribute("openLesson", openLesson);
		model.addAttribute("openQuiz", openQuiz);

		return "teacher-creates-course";
	}

	@Transactional
	@PostMapping("/teacher-creates-course")
	public String saveCourse(@ModelAttribute Course formCourse,
			@RequestParam(value = "thumbnailFile", required = false) MultipartFile thumbnail,
			@RequestParam String action, @RequestParam(required = false) List<String> highlightTexts, Model model,
			HttpSession session, RedirectAttributes ra) throws IOException {

		Teacher teacher = sessionTeacher(session);
		if (teacher == null) {
			session.invalidate();
			return "redirect:/teacher-auth";
		}
		Integer teacherId = teacher.getTeacherId();

		if (teacher.getStatus() == TeacherStatus.BLOCKED) {
			model.addAttribute("error", "You are blocked by admin. No activity allowed.");
			model.addAttribute("course", formCourse);
			return "teacher-creates-course";
		}

		if (teacher.getStatus() == TeacherStatus.SUSPENDED) {
			model.addAttribute("error", "Your account is suspended. You cannot create or edit courses.");
			model.addAttribute("course", formCourse);
			return "teacher-creates-course";
		}

		/* ================= HIGHLIGHT VALIDATION ================= */

		if (highlightTexts != null) {

			// remove empty entries first
			highlightTexts.removeIf(t -> t == null || t.trim().isEmpty());

			if (highlightTexts.size() > 8) {
				model.addAttribute("error", "Maximum 8 highlights allowed.");
				model.addAttribute("course", formCourse); // keep form data
				return "teacher-creates-course";
			}
		}

		Course course;

		/* ================= CREATE vs UPDATE ================= */

		if (formCourse.getCourseId() != null) {
			// UPDATE - only the owning teacher may edit
			course = ownedCourse(formCourse.getCourseId(), teacherId);
			if (course == null) {
				return "redirect:/teacher-course";
			}

			course.setTitle(formCourse.getTitle());
			course.setDescription(formCourse.getDescription());
			course.setLevel(formCourse.getLevel());
			course.setType(formCourse.getType());
			course.setPrice(formCourse.getPrice());

		} else {
			// CREATE
			boolean exists = courseRepo.existsByTeacherTeacherIdAndTitleAndStatusNot(teacherId, formCourse.getTitle(),
					CourseStatus.DELETED);

			if (exists) {
				model.addAttribute("course", formCourse);
				model.addAttribute("error", "You already created a course with this title.");
				return "teacher-creates-course";
			}

			course = new Course();
			course.setTeacher(teacher);
			course.setTitle(formCourse.getTitle());
			course.setDescription(formCourse.getDescription());
			course.setLevel(formCourse.getLevel());
			course.setType(formCourse.getType());
			course.setPrice(formCourse.getPrice());
		}

		course.setStatus("publish".equals(action) ? CourseStatus.PUBLISHED : CourseStatus.DRAFT);

		/* ================= SAVE COURSE FIRST (NO HIGHLIGHTS) ================= */

		course = courseRepo.save(course); // ID guaranteed here

		/* ================= THUMBNAIL ================= */

		String thumbnailError = null;
		if (thumbnail != null && !thumbnail.isEmpty()) {
			try {
				course.setThumbnailURL(saveThumbnail(thumbnail, course.getCourseId()));
			} catch (IllegalArgumentException e) {
				thumbnailError = e.getMessage();
			}
		}

		/* ================= HIGHLIGHTS ================= */

		course.getHighlights().clear(); // orphanRemoval = true

		if (highlightTexts != null) {
			for (String text : highlightTexts) {
				if (text != null && !text.trim().isEmpty()) {
					CourseHighlight h = new CourseHighlight();
					h.setCourse(course);
					h.setText(text.trim());
					course.getHighlights().add(h);
				}
			}
		}

		courseRepo.save(course);

		/* ================= REDIRECT ================= */

		if (thumbnailError != null) {
			ra.addFlashAttribute("error", "Course saved, but the thumbnail was rejected: " + thumbnailError);
			return "redirect:/teacher-creates-course?courseId=" + course.getCourseId();
		}

		if ("publish".equals(action)) {
			return "redirect:/teacher-course";
		}

		return "redirect:/teacher-creates-course?courseId=" + course.getCourseId();
	}

	@GetMapping("/teacher-course/edit/{id}")
	public String editCourse(@PathVariable Integer id, HttpSession session) {

		Teacher teacher = sessionTeacher(session);
		if (teacher == null) {
			session.invalidate();
			return "redirect:/teacher-auth";
		}

		if (teacher.getStatus() == TeacherStatus.BLOCKED) {
			return "redirect:/teacher-course?error=blocked";
		}

		if (teacher.getStatus() == TeacherStatus.SUSPENDED) {
			return "redirect:/teacher-course?error=suspended";
		}

		if (ownedCourse(id, teacher.getTeacherId()) == null) {
			return "redirect:/teacher-course";
		}

		return "redirect:/teacher-creates-course?courseId=" + id;
	}

	@PostMapping("/teacher-course/delete/{id}")
	public String deleteCourse(@PathVariable("id") Integer courseId, HttpSession session) {

		Course course = ownedCourse(courseId, sessionTeacherId(session));

		if (course != null) {
			course.setStatus(CourseStatus.DELETED);
			courseRepo.save(course);
		}

		return "redirect:/teacher-course";
	}

	@PostMapping("/teacher-course/status")
	public String updateCourseStatus(@RequestParam Integer courseId, @RequestParam String action,
			HttpSession session) {

		Teacher teacher = sessionTeacher(session);
		if (teacher == null) {
			session.invalidate();
			return "redirect:/teacher-auth";
		}
		if (teacher.getStatus() == TeacherStatus.BLOCKED) {
			return "redirect:/teacher-course?error=blocked";
		}

		if (teacher.getStatus() == TeacherStatus.SUSPENDED) {
			return "redirect:/teacher-course?error=suspended";
		}

		Course course = ownedCourse(courseId, teacher.getTeacherId());
		if (course == null) {
			return "redirect:/teacher-course";
		}

		if ("publish".equals(action)) {
			course.setStatus(CourseStatus.PUBLISHED);
		} else {
			course.setStatus(CourseStatus.DRAFT);
		}

		courseRepo.save(course);

		return "redirect:/teacher-course";
	}

	/** Stored as /uploads/course-thumbnails/{courseId}/{timestamp}_{name} (same layout as before). */
	private String saveThumbnail(MultipartFile file, Integer courseId) throws IOException {
		return fileStorage.store(file, "course-thumbnails/" + courseId, FileStorageService.Kind.IMAGE);
	}

	@PostMapping("/teacher-course/thumbnail")
	public String updateThumbnail(@RequestParam Integer courseId,
			@RequestParam(required = false) MultipartFile thumbnailFile, HttpSession session, RedirectAttributes ra)
			throws IOException {

		Course course = ownedCourse(courseId, sessionTeacherId(session));
		if (course == null) {
			return "redirect:/teacher-course";
		}

		try {
			course.setThumbnailURL(saveThumbnail(thumbnailFile, courseId));
		} catch (IllegalArgumentException e) {
			ra.addFlashAttribute("error", e.getMessage());
			return "redirect:/teacher-creates-course?courseId=" + courseId;
		}
		courseRepo.save(course);

		return "redirect:/teacher-creates-course?courseId=" + courseId + "&msg=thumbnail_updated";
	}

	// read-only transaction: the lazy collections used below (and by the page) load inside it
	@Transactional(readOnly = true)
	@GetMapping("/teacher-course/analytics/{id}")
	public String courseAnalytics(@PathVariable Integer id, Model model, HttpSession session) {

		Course course = ownedCourse(id, sessionTeacherId(session));

		if (course == null) {
			return "redirect:/teacher-course";
		}

		long totalStudents = course.getEnrollments().size();

		long activeStudents = course.getEnrollments().stream().filter(e -> e.getStatus().name().equals("ACTIVE"))
				.count();

		long suspendedStudents = course.getEnrollments().stream().filter(e -> e.getStatus().name().equals("SUSPENDED"))
				.count();

		long moduleCount = moduleRepo.countByCourseCourseId(id);

		long lessonCount = course.getModules().stream().mapToLong(m -> m.getLessons().size()).sum();

		long quizCount = course.getModules().stream().flatMap(m -> m.getLessons().stream())
				.filter(l -> l.getQuiz() != null).count();

		List<Map<String, Object>> studentProgressList = new ArrayList<>();

		course.getEnrollments().forEach(enrollment -> {

			Integer studentId = enrollment.getStudent().getStudid();

			long completedLessons = progressRepo
					.countByStudentStudidAndLessonModuleCourseCourseIdAndCompletedTrue(studentId, course.getCourseId());

			int progress = 0;

			if (lessonCount > 0) {
				progress = (int) ((completedLessons * 100) / lessonCount);
			}

			Map<String, Object> data = new HashMap<>();

			data.put("student", enrollment.getStudent());
			data.put("completed", completedLessons);
			data.put("total", lessonCount);
			data.put("progress", progress);

			studentProgressList.add(data);
		});

		model.addAttribute("course", course);
		model.addAttribute("totalStudents", totalStudents);
		model.addAttribute("activeStudents", activeStudents);
		model.addAttribute("suspendedStudents", suspendedStudents);
		model.addAttribute("moduleCount", moduleCount);
		model.addAttribute("lessonCount", lessonCount);
		model.addAttribute("quizCount", quizCount);
		model.addAttribute("modules", course.getModules());
		model.addAttribute("studentProgressList", studentProgressList);

		return "course-analytics";
	}

}
