package com.example.demo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.example.demo.entity.InternshipApplication;
import com.example.demo.entity.StudentNotification;
import com.example.demo.enums.ApplicationStatus;
import com.example.demo.repository.StudentNotificationRepository;

/**
 * Creates in-app notifications for students. Like mail, a failure here is logged and
 * swallowed so it can never undo the admin action that triggered it.
 */
@Service
public class NotificationService {

	private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

	private final StudentNotificationRepository repo;

	public NotificationService(StudentNotificationRepository repo) {
		this.repo = repo;
	}

	public void notify(Integer studentId, String title, String message, String link) {
		if (studentId == null) {
			return;
		}
		try {
			repo.save(new StudentNotification(studentId, cut(title, 150), cut(message, 500), safeLink(link)));
		} catch (RuntimeException e) {
			log.warn("Could not save notification for student {}: {}", studentId, e.getMessage());
		}
	}

	/** Tell the applicant their application moved to a new status. Statuses the student set themself are skipped. */
	public void applicationStatusChanged(InternshipApplication app) {
		if (app == null || app.getStudent() == null || app.getInternship() == null) {
			return;
		}
		String title = app.getInternship().getTitle();
		String link = "/student-internship-detail?id=" + app.getInternship().getId();
		ApplicationStatus status = app.getStatus();
		String[] text = switch (status) {
		case ACCEPTED -> new String[] { "Application accepted", "Your application for " + title + " was accepted." };
		case REJECTED -> new String[] { "Application update",
				"Your application for " + title + " was not selected this time." };
		case PASSED -> new String[] { "Test passed", "You passed the screening test for " + title + "." };
		case FAILED -> new String[] { "Test result", app.isAllowReattempt()
				? "You can retake the screening test for " + title + "."
				: "You did not pass the screening test for " + title + "." };
		case SELECTED -> new String[] { "You were selected!",
				"Congratulations, you were selected for " + title + ". Check your email for the offer letter." };
		case COMPLETED -> new String[] { "Certificate issued",
				"You completed " + title + ". Your certificate is ready." };
		default -> null;
		};
		if (text != null) {
			notify(app.getStudent().getStudid(), text[0], text[1], link);
		}
	}

	private static String cut(String s, int max) {
		if (s == null) {
			return "";
		}
		return s.length() <= max ? s : s.substring(0, max - 1) + "…";
	}

	/** Only same-site paths, so a notification can never send the student to another site. */
	static String safeLink(String link) {
		if (link == null || !link.startsWith("/") || link.startsWith("//") || link.contains("\\")
				|| link.contains("\r") || link.contains("\n") || link.length() > 255) {
			return null;
		}
		return link;
	}
}
