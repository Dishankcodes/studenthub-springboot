package com.example.demo.config;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.example.demo.entity.Lesson;
import com.example.demo.repository.EnrollmentRepository;
import com.example.demo.repository.LessonRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Central login / role check for every request.
 *
 * Session attributes set at login:
 *   admin   -> "adminEmail"
 *   teacher -> "teacherId"
 *   student -> "studentId"
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

	private final LessonRepository lessonRepo;
	private final EnrollmentRepository enrollmentRepo;

	public AuthInterceptor(LessonRepository lessonRepo, EnrollmentRepository enrollmentRepo) {
		this.lessonRepo = lessonRepo;
		this.enrollmentRepo = enrollmentRepo;
	}

	/** Pages anyone can open. */
	private static final List<String> PUBLIC_EXACT = List.of("/", "/index", "/about", "/blog", "/career", "/courses",
			"/error", "/favicon.ico", "/admin-login", "/student-login", "/teacher-auth", "/teacher-register",
			"/teacher-otp", "/teacher-send-otp", "/teacher-verify-otp", "/teacher-resend-otp", "/logout",
			"/admin-logout", "/student-logout", "/student-forgot-password", "/student-reset-password",
			"/student-verify-email", "/student-verify-email/resend",
			// static info / landing pages (IndexController)
			"/student-privacy", "/teacher-homepage", "/teacher_about", "/teacher-privacy", "/admin-homepage",
			"/admin_about",
			// hosting health check
			"/actuator/health", "/robots.txt");

	private static final List<String> PUBLIC_PREFIX = List.of("/css/", "/images/", "/javascript/", "/js/",
			"/verify/");

	@Override
	public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
		String path = req.getRequestURI().substring(req.getContextPath().length());
		String method = req.getMethod();
		HttpSession session = req.getSession(false);

		boolean isAdmin = session != null && session.getAttribute("adminEmail") != null;
		boolean isTeacher = session != null && session.getAttribute("teacherId") != null;
		boolean isStudent = session != null && session.getAttribute("studentId") != null;

		if (PUBLIC_EXACT.contains(path) || PUBLIC_PREFIX.stream().anyMatch(path::startsWith)) {
			return true;
		}

		// Login form submissions (the GET of the same URL is the protected dashboard)
		if ("POST".equals(method) && (path.equals("/admin-dashboard") || path.equals("/student-dashboard")
				|| path.equals("/teacher-dashboard"))) {
			return true;
		}

		if (path.startsWith("/uploads/")) {
			return checkUpload(path, req, res, session, isAdmin, isTeacher, isStudent);
		}

		if (isAdminPath(path)) {
			return allow(isAdmin, res, req, "/admin-login");
		}
		if (isTeacherPath(path)) {
			return allow(isTeacher, res, req, "/teacher-auth");
		}
		if (isStudentPath(path)) {
			return allow(isStudent, res, req, "/student-login");
		}

		// Anything not classified requires some login
		return allow(isAdmin || isTeacher || isStudent, res, req, "/student-login");
	}

	static boolean isAdminPath(String p) {
		return p.startsWith("/admin") || p.startsWith("/manage-") || p.startsWith("/certificate-template/");
	}

	static boolean isTeacherPath(String p) {
		return p.startsWith("/teacher");
	}

	static boolean isStudentPath(String p) {
		return p.startsWith("/student") || p.startsWith("/chat/") || p.startsWith("/connection/");
	}

	private boolean allow(boolean ok, HttpServletResponse res, HttpServletRequest req, String loginUrl)
			throws Exception {
		if (ok) {
			return true;
		}
		boolean ajax = "XMLHttpRequest".equals(req.getHeader("X-Requested-With"))
				|| (req.getHeader("Accept") != null && req.getHeader("Accept").contains("application/json"));
		if (ajax || !"GET".equals(req.getMethod())) {
			res.sendError(HttpServletResponse.SC_UNAUTHORIZED);
		} else {
			res.sendRedirect(req.getContextPath() + loginUrl);
		}
		return false;
	}

	private boolean checkUpload(String path, HttpServletRequest req, HttpServletResponse res, HttpSession session,
			boolean isAdmin, boolean isTeacher, boolean isStudent) throws Exception {

		// Uploaded files must never run as HTML/JS in our origin
		res.setHeader("X-Content-Type-Options", "nosniff");
		if (!path.toLowerCase().endsWith(".pdf")) {
			res.setHeader("Content-Security-Policy", "sandbox; default-src 'none'; img-src 'self'; media-src 'self'");
		}

		String[] parts = path.split("/"); // "", "uploads", folder, ...
		String folder = parts.length > 2 ? parts[2] : "";

		switch (folder) {
		case "course-thumbnails", "profile", "teacher":
			return true;

		case "certificate-templates", "cert-sign":
			return deny(isAdmin, res);

		case "lesson-videos", "lesson-notes": {
			if (isAdmin) {
				return true;
			}
			Integer lessonId = parts.length > 3 ? parseInt(parts[3]) : null;
			Lesson lesson = lessonId == null ? null : lessonRepo.findById(lessonId).orElse(null);
			if (lesson == null) {
				return deny(false, res);
			}
			if (lesson.isFreePreview()) {
				return true;
			}
			var course = lesson.getModule().getCourse();
			if (isTeacher && course.getTeacher() != null
					&& course.getTeacher().getTeacherId().equals(session.getAttribute("teacherId"))) {
				return true;
			}
			if (isStudent) {
				Integer sid = (Integer) session.getAttribute("studentId");
				return deny(enrollmentRepo.existsByStudentStudidAndCourseCourseId(sid, course.getCourseId()), res);
			}
			return deny(false, res);
		}

		case "certificates": {
			if (isAdmin) {
				return true;
			}
			// /uploads/certificates/student-{id}/...
			String owner = parts.length > 3 ? parts[3] : "";
			return deny(isStudent && owner.equals("student-" + session.getAttribute("studentId")), res);
		}

		default:
			// announcements, resumes, teacher-notes, ...: any logged-in user
			return deny(isAdmin || isTeacher || isStudent, res);
		}
	}

	private boolean deny(boolean ok, HttpServletResponse res) throws Exception {
		if (!ok) {
			res.sendError(HttpServletResponse.SC_FORBIDDEN);
		}
		return ok;
	}

	private static Integer parseInt(String s) {
		try {
			return Integer.valueOf(s);
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
