package com.example.demo.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.example.demo.entity.ChatUser;
import com.example.demo.entity.Student;
import com.example.demo.enums.ConnectionStatus;
import com.example.demo.enums.UserType;
import com.example.demo.repository.ChatUserRepository;
import com.example.demo.repository.ConnectionRepository;
import com.example.demo.repository.StudentRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@ControllerAdvice
public class StudentGlobalModel {

	@Autowired
	private StudentRepository studentRepo;
	
	@Autowired
	private ChatUserRepository chatUserRepo;
	
	@Autowired
	private ConnectionRepository connectionRepo;

	@Autowired
	private com.example.demo.repository.StudentNotificationRepository notificationRepo;

	/** Unread in-app notifications, shown as a badge on the sidebar's Notifications link. */
	@ModelAttribute("unreadAlerts")
	public Long unreadAlerts(HttpSession session, HttpServletRequest req) {
		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null || !isStudentPage(req))
			return 0L;
		return notificationRepo.countByStudentIdAndReadAtIsNull(studentId);
	}
	

	/** Only student pages need these values; skip the DB queries for admin/teacher/AJAX requests. */
	private static boolean isStudentPage(HttpServletRequest req) {
		String p = req.getRequestURI().substring(req.getContextPath().length());
		return (p.startsWith("/student") || p.startsWith("/chat") || p.startsWith("/connection"))
				&& !p.endsWith("-ajax");
	}

	@ModelAttribute("loggedStudent")
	public Student loggedStudent(HttpSession session, HttpServletRequest req) {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null || !isStudentPage(req))
			return null;

		return studentRepo.findById(studentId).orElse(null);
	}

	@ModelAttribute("notifCount")
	public Long notificationCount(HttpSession session, HttpServletRequest req) {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null || !isStudentPage(req))
			return 0L;

		ChatUser me = chatUserRepo.findByRefIdAndType(studentId, UserType.STUDENT).orElse(null);
		if (me == null)
			return 0L;

		return connectionRepo.countByReceiverIdAndStatus(
				me.getId(),
				ConnectionStatus.PENDING
		);
	}
}