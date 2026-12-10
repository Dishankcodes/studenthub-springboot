package com.example.demo.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.example.demo.entity.AdminAuditLog;
import com.example.demo.repository.AdminAuditLogRepository;
import com.example.demo.security.LoginRateLimiter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Writes an audit entry for every admin change (any successful POST made with an
 * admin session) and for every admin sign-in attempt.
 *
 * Only identifiers and short choice values (ids, status, score...) are recorded,
 * never passwords or free text such as messages and descriptions.
 */
@Component
public class AdminAuditInterceptor implements HandlerInterceptor {

	private static final Logger log = LoggerFactory.getLogger(AdminAuditInterceptor.class);

	/** Path prefix → readable action. First match wins, so longer prefixes come first. */
	private static final Map<String, String> ACTIONS = new LinkedHashMap<>();
	static {
		ACTIONS.put("/admin-student/delete", "Deleted student");
		ACTIONS.put("/manage-instructor/status", "Changed instructor status");
		ACTIONS.put("/manage-course/status", "Changed course status");
		ACTIONS.put("/manage-course/delete", "Deleted course");
		ACTIONS.put("/admin/delete-note", "Deleted note");
		ACTIONS.put("/admin/notes/approve", "Approved note");
		ACTIONS.put("/admin/notes/reject", "Rejected note");
		ACTIONS.put("/admin-note-categories/toggle", "Toggled note category");
		ACTIONS.put("/admin-note-categories", "Added note category");
		ACTIONS.put("/certificate-template/save", "Saved certificate template");
		ACTIONS.put("/certificate-template/activate", "Activated certificate template");
		ACTIONS.put("/admin/internship/save", "Posted internship");
		ACTIONS.put("/admin/application/update", "Updated application status");
		ACTIONS.put("/admin/toggle-test", "Turned internship test on/off");
		ACTIONS.put("/admin/enable-test", "Enabled internship test");
		ACTIONS.put("/admin-internship-test/confirm", "Published internship test");
		ACTIONS.put("/admin-internship-test/delete", "Deleted test question");
		ACTIONS.put("/admin-internship-test", "Edited internship test");
		ACTIONS.put("/admin-test-result/update", "Updated test result");
		ACTIONS.put("/admin/allow-reattempt", "Allowed test retake");
		ACTIONS.put("/admin-evaluate-answer", "Graded test answer");
		ACTIONS.put("/admin-finalize-score", "Finalized test score");
		ACTIONS.put("/admin-announcement/create", "Created announcement");
		ACTIONS.put("/admin-announcement/update", "Updated announcement");
		ACTIONS.put("/admin-announcement/delete", "Deleted announcement");
		ACTIONS.put("/admin-announcement/pin", "Pinned/unpinned announcement");
		ACTIONS.put("/admin/select-student", "Selected student for internship");
		ACTIONS.put("/admin/give-badge", "Gave badge");
		ACTIONS.put("/admin/give-certificate", "Issued certificate");
	}

	/** Chat messages are not admin changes; recording each one would bury the log. */
	private static final Set<String> SKIP = Set.of("/admin/send");

	/** Request parameters safe and useful to keep. */
	private static final Set<String> KEPT_PARAMS = Set.of("status", "result", "score", "marks", "active", "hasTest",
			"pinned", "type", "audience", "badge");

	private static final String LOGIN_PATH = "/admin-dashboard";

	private final AdminAuditLogRepository repo;
	private final LoginRateLimiter rateLimiter;

	public AdminAuditInterceptor(AdminAuditLogRepository repo, LoginRateLimiter rateLimiter) {
		this.repo = repo;
		this.rateLimiter = rateLimiter;
	}

	@Override
	public void afterCompletion(HttpServletRequest req, HttpServletResponse res, Object handler, Exception ex) {
		if (!"POST".equals(req.getMethod()) || ex != null) {
			return;
		}
		String path = req.getRequestURI().substring(req.getContextPath().length());
		if (SKIP.contains(path)) {
			return;
		}
		HttpSession session = req.getSession(false);
		String admin = session == null ? null : (String) session.getAttribute("adminEmail");
		int status = res.getStatus();

		try {
			if (path.equals(LOGIN_PATH)) {
				// success redirects to the dashboard; failure re-renders the login page
				if (admin != null && status >= 300 && status < 400) {
					save(admin, "Signed in", path, null, req);
				} else {
					save(req.getParameter("email"), "Failed sign-in", path, null, req);
				}
				return;
			}
			if (admin == null || status >= 400 || !isAdminAction(path)) {
				return;
			}
			save(admin, actionFor(path), path, details(req), req);
		} catch (RuntimeException e) {
			// the audit trail must never break the admin's request
			log.warn("Could not write admin audit entry for {}: {}", path, e.getMessage());
		}
	}

	static boolean isAdminAction(String path) {
		return AuthInterceptor.isAdminPath(path) || path.startsWith("/admin/");
	}

	static String actionFor(String path) {
		for (Map.Entry<String, String> e : ACTIONS.entrySet()) {
			if (path.equals(e.getKey()) || path.startsWith(e.getKey() + "/")) {
				return e.getValue();
			}
		}
		return "Admin change";
	}

	/** "studentId=5, status=BLOCKED" from id-like and short choice parameters only. */
	static String details(HttpServletRequest req) {
		List<String> parts = new ArrayList<>();
		req.getParameterMap().forEach((name, values) -> {
			boolean idLike = name.equalsIgnoreCase("id") || name.endsWith("Id") || name.endsWith("id");
			if ((idLike || KEPT_PARAMS.contains(name)) && values.length > 0) {
				String v = String.join("|", values);
				parts.add(name + "=" + (v.length() > 40 ? v.substring(0, 40) + "…" : v));
			}
		});
		return parts.isEmpty() ? null : String.join(", ", parts);
	}

	private void save(String admin, String action, String path, String details, HttpServletRequest req) {
		repo.save(new AdminAuditLog(admin, action, path, details, rateLimiter.clientKey(req)));
	}
}
