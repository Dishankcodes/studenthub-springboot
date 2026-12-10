package com.example.demo.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** An in-app message for one student (application updates, test results, certificates). */
@Entity
@Table(name = "student_notification", indexes = @Index(name = "idx_notif_student", columnList = "student_id, read_at"))
public class StudentNotification {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "student_id", nullable = false)
	private Integer studentId;

	@Column(nullable = false, length = 150)
	private String title;

	@Column(nullable = false, length = 500)
	private String message;

	/** Optional in-app path to open, e.g. /student-internships. Always a local path. */
	@Column(length = 255)
	private String link;

	@Column(nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "read_at")
	private LocalDateTime readAt;

	protected StudentNotification() {
	}

	public StudentNotification(Integer studentId, String title, String message, String link) {
		this.studentId = studentId;
		this.title = title;
		this.message = message;
		this.link = link;
		this.createdAt = LocalDateTime.now();
	}

	public Long getId() {
		return id;
	}

	public Integer getStudentId() {
		return studentId;
	}

	public String getTitle() {
		return title;
	}

	public String getMessage() {
		return message;
	}

	public String getLink() {
		return link;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public LocalDateTime getReadAt() {
		return readAt;
	}

	public boolean isUnread() {
		return readAt == null;
	}

	public void markRead() {
		if (readAt == null) {
			readAt = LocalDateTime.now();
		}
	}
}
