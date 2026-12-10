package com.example.demo.Service;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * BCrypt password hashing.
 *
 * Existing accounts were stored in plain text. {@link #matches} still accepts
 * those legacy values so nobody is locked out, and {@link #needsUpgrade} tells
 * the caller to re-save the account with a hash after a successful login.
 */
@Service
public class PasswordService {

	private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

	public String hash(String raw) {
		return encoder.encode(raw);
	}

	public boolean isHashed(String stored) {
		return stored != null && stored.matches("^\\$2[aby]\\$\\d{2}\\$.{53}$");
	}

	public boolean matches(String raw, String stored) {
		if (raw == null || stored == null) {
			return false;
		}
		if (isHashed(stored)) {
			return encoder.matches(raw, stored);
		}
		// legacy plain-text value
		return java.security.MessageDigest.isEqual(raw.getBytes(), stored.getBytes());
	}

	public boolean needsUpgrade(String stored) {
		return stored != null && !isHashed(stored);
	}
}
