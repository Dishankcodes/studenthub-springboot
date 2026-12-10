package com.example.demo.Controllers;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.Service.FileStorageService;
import com.example.demo.entity.Lesson;
import com.example.demo.entity.NoteCategory;
import com.example.demo.entity.Teacher;
import com.example.demo.entity.TeacherNotes;
import com.example.demo.enums.NoteStatus;
import com.example.demo.enums.TeacherStatus;
import com.example.demo.repository.LessonRepository;
import com.example.demo.repository.NoteCategoryRepository;
import com.example.demo.repository.TeacherNotesRepository;
import com.example.demo.repository.TeacherRepository;

import jakarta.servlet.http.HttpSession;

@Controller
public class TeacherUploadController {

	@Autowired
	private LessonRepository lessonRepo;

	@Autowired
	private TeacherRepository teacherRepo;

	@Autowired
	private TeacherNotesRepository teacherNoteRepo;

	@Autowired
	private NoteCategoryRepository categoryRepo;

	@Autowired
	private FileStorageService fileStorage;

	/** Returns the lesson only if its course belongs to the logged-in teacher, otherwise null. */
	private Lesson ownedLesson(Integer lessonId, HttpSession session) {
		Integer teacherId = (Integer) session.getAttribute("teacherId");
		if (lessonId == null || teacherId == null) {
			return null;
		}
		Lesson lesson = lessonRepo.findById(lessonId).orElse(null);
		if (lesson == null || lesson.getModule() == null || lesson.getModule().getCourse() == null
				|| lesson.getModule().getCourse().getTeacher() == null
				|| !teacherId.equals(lesson.getModule().getCourse().getTeacher().getTeacherId())) {
			return null;
		}
		return lesson;
	}

	private static String lessonRedirect(Lesson lesson, String msg) {
		Integer moduleId = lesson.getModule().getModuleId();
		return "redirect:/teacher-creates-course?courseId=" + lesson.getModule().getCourse().getCourseId()
				+ "&openModule=" + moduleId + "&openLesson=" + lesson.getLessonId()
				+ (msg != null ? "&msg=" + msg : "") + "#module-" + moduleId;
	}

	@PostMapping("/teacher/lesson/video")
	public String uploadLessonVideo(@RequestParam Integer lessonId,
			@RequestParam(value = "videoFile", required = false) MultipartFile videoFile,
			@RequestParam(required = false) boolean freePreview, HttpSession session, RedirectAttributes ra)
			throws IOException {

		Lesson lesson = ownedLesson(lessonId, session);
		if (lesson == null) {
			return "redirect:/teacher-course";
		}

		// No file selected
		if (videoFile == null || videoFile.isEmpty()) {
			return lessonRedirect(lesson, "video_error");
		}

		boolean alreadyExists = lesson.getContentUrl() != null;

		try {
			// stored as /uploads/lesson-videos/{lessonId}/{timestamp}_{name} (same layout as before)
			lesson.setContentUrl(fileStorage.store(videoFile, "lesson-videos/" + lessonId, FileStorageService.Kind.VIDEO));
		} catch (IllegalArgumentException e) {
			ra.addFlashAttribute("error", e.getMessage());
			return lessonRedirect(lesson, null);
		}
		lesson.setFreePreview(freePreview);

		lessonRepo.save(lesson);

		return lessonRedirect(lesson, alreadyExists ? "video_updated" : "video_uploaded");
	}

	@PostMapping("/teacher/lesson/notes")
	public String uploadLessonNotes(@RequestParam Integer lessonId,
			@RequestParam(required = false) MultipartFile notesFile,
			@RequestParam(required = false, defaultValue = "false") boolean freePreview, HttpSession session,
			RedirectAttributes ra) throws IOException {

		Lesson lesson = ownedLesson(lessonId, session);
		if (lesson == null) {
			return "redirect:/teacher-course";
		}

		boolean alreadyExists = lesson.getContentUrl() != null;

		try {
			// stored as /uploads/lesson-notes/{lessonId}/{timestamp}_{name} (same layout as before)
			lesson.setContentUrl(
					fileStorage.store(notesFile, "lesson-notes/" + lessonId, FileStorageService.Kind.DOCUMENT));
		} catch (IllegalArgumentException e) {
			ra.addFlashAttribute("error", e.getMessage());
			return lessonRedirect(lesson, null);
		}
		lesson.setFreePreview(freePreview);

		lessonRepo.save(lesson);

		return lessonRedirect(lesson, alreadyExists ? "notes_updated" : "notes_uploaded");
	}

	// ===== TEACHER NOTES (reviewed by admin) =====

	@PostMapping("/teacher-notes/upload")
	public String uploadTeacherNote(@RequestParam String title, @RequestParam(required = false) String description,
			@RequestParam Integer categoryId, @RequestParam(required = false) MultipartFile file,
			HttpSession session, RedirectAttributes ra) throws IOException {

		Integer teacherId = (Integer) session.getAttribute("teacherId");
		Teacher teacher = teacherId == null ? null : teacherRepo.findById(teacherId).orElse(null);
		if (teacher == null) {
			session.invalidate();
			return "redirect:/teacher-auth";
		}

		if (teacher.getStatus() == TeacherStatus.BLOCKED) {
			return "redirect:/teacher-activity?error=blocked";
		}

		if (teacher.getStatus() == TeacherStatus.SUSPENDED) {
			return "redirect:/teacher-activity?error=suspended";
		}

		NoteCategory category = categoryRepo.findById(categoryId).orElse(null);
		if (category == null) {
			ra.addFlashAttribute("uploadError", "Please choose a valid category.");
			return "redirect:/teacher-activity";
		}

		String fileUrl;
		try {
			// stored as /uploads/teacher-notes/{timestamp}_{name} (same layout as before)
			fileUrl = fileStorage.store(file, "teacher-notes", FileStorageService.Kind.DOCUMENT);
		} catch (IllegalArgumentException e) {
			ra.addFlashAttribute("uploadError", e.getMessage());
			return "redirect:/teacher-activity";
		}

		TeacherNotes note = new TeacherNotes();
		note.setTitle(title);
		note.setDescription(description);
		note.setTeacher(teacher);
		note.setCategory(category);
		note.setStatus(NoteStatus.PENDING);
		note.setApproved(false);
		note.setFileUrl(fileUrl);

		teacherNoteRepo.save(note);

		return "redirect:/teacher-activity?msg=pending";
	}
}
