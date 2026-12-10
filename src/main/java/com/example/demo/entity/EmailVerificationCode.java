package com.example.demo.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/**
 * A one-time code mailed to a new student to confirm they own the address.
 * Only a BCrypt hash of the code is stored, so a database leak does not
 * reveal live codes.
 */
@Entity
@Table(name = "email_verification_code", indexes = @Index(name = "idx_verify_email", columnList = "email"))
public class EmailVerificationCode {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private String email;

	@Column(nullable = false, length = 100)
	private String codeHash;

	@Column(nullable = false)
	private LocalDateTime expiresAt;

	@Column(nullable = false)
	private int attempts;

	protected EmailVerificationCode() {
	}

	public EmailVerificationCode(String email, String codeHash, LocalDateTime expiresAt) {
		this.email = email;
		this.codeHash = codeHash;
		this.expiresAt = expiresAt;
	}

	public Long getId() {
		return id;
	}

	public String getEmail() {
		return email;
	}

	public String getCodeHash() {
		return codeHash;
	}

	public LocalDateTime getExpiresAt() {
		return expiresAt;
	}

	public int getAttempts() {
		return attempts;
	}

	public void incrementAttempts() {
		attempts++;
	}

	public boolean isExpired() {
		return LocalDateTime.now().isAfter(expiresAt);
	}
}
