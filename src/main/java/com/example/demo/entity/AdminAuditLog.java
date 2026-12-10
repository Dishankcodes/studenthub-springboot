package com.example.demo.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** One admin action (or admin sign-in attempt), for the audit log page. */
@Entity
@Table(name = "admin_audit_log", indexes = @Index(name = "idx_audit_created", columnList = "createdAt"))
public class AdminAuditLog {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private LocalDateTime createdAt;

	/** Admin who acted; for a failed sign-in, the email that was typed. */
	@Column(length = 255)
	private String adminEmail;

	@Column(nullable = false, length = 100)
	private String action;

	@Column(length = 255)
	private String path;

	@Column(length = 500)
	private String details;

	@Column(length = 64)
	private String ip;

	protected AdminAuditLog() {
	}

	public AdminAuditLog(String adminEmail, String action, String path, String details, String ip) {
		this.createdAt = LocalDateTime.now();
		this.adminEmail = cut(adminEmail, 255);
		this.action = cut(action, 100);
		this.path = cut(path, 255);
		this.details = cut(details, 500);
		this.ip = cut(ip, 64);
	}

	private static String cut(String s, int max) {
		return s == null || s.length() <= max ? s : s.substring(0, max);
	}

	public Long getId() {
		return id;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public String getAdminEmail() {
		return adminEmail;
	}

	public String getAction() {
		return action;
	}

	public String getPath() {
		return path;
	}

	public String getDetails() {
		return details;
	}

	public String getIp() {
		return ip;
	}
}
