package com.example.demo.security;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;

/**
 * In-memory, per-client brute-force throttle for the login and OTP-send endpoints.
 *
 * There is no Spring Security / Redis here, so this is a lightweight guard: it counts
 * failures per client key (IP) within a sliding window and blocks that key for a cooldown
 * once the limit is hit. Successful logins clear the counter. Keying by IP (not by account)
 * avoids letting an attacker lock a victim out of their own account from elsewhere.
 *
 * State lives in one process. The app runs as a single instance, so that is sufficient;
 * a multi-instance deployment would need a shared store.
 */
@Component
public class LoginRateLimiter {

	private static final int MAX_FAILURES = 5;
	private static final Duration WINDOW = Duration.ofMinutes(15);
	private static final Duration BLOCK = Duration.ofMinutes(15);
	private static final int MAX_ENTRIES = 10_000; // bound memory against IP-spraying

	private static final class Counter {
		int failures;
		long windowStart;
		long blockedUntil;
	}

	private final Map<String, Counter> counters = new ConcurrentHashMap<>();

	/** Seconds the caller must wait, or 0 if it may proceed. */
	public long blockedForSeconds(String key) {
		Counter c = counters.get(key);
		if (c == null) {
			return 0;
		}
		long now = System.currentTimeMillis();
		synchronized (c) {
			if (c.blockedUntil > now) {
				return (c.blockedUntil - now + 999) / 1000;
			}
		}
		return 0;
	}

	/** Record a failed attempt; starts a block once the limit is reached. */
	public void recordFailure(String key) {
		long now = System.currentTimeMillis();
		if (counters.size() > MAX_ENTRIES) {
			counters.values().removeIf(c -> c.blockedUntil < now && now - c.windowStart > WINDOW.toMillis());
		}
		Counter c = counters.computeIfAbsent(key, k -> new Counter());
		synchronized (c) {
			if (now - c.windowStart > WINDOW.toMillis()) {
				c.windowStart = now;
				c.failures = 0;
			}
			c.failures++;
			if (c.failures >= MAX_FAILURES) {
				c.blockedUntil = now + BLOCK.toMillis();
			}
		}
	}

	/** Clear the counter after a successful login. */
	public void reset(String key) {
		counters.remove(key);
	}

	/** User-facing lockout message for the given wait time. */
	public static String waitMessage(long seconds) {
		long minutes = Math.max(1, (seconds + 59) / 60);
		return "Too many attempts. Please try again in " + minutes + (minutes == 1 ? " minute." : " minutes.");
	}

	/** Client IP, honouring the proxy header set in front of the app (first hop). */
	public String clientKey(HttpServletRequest request) {
		String xff = request.getHeader("X-Forwarded-For");
		if (xff != null && !xff.isBlank()) {
			int comma = xff.indexOf(',');
			return (comma > 0 ? xff.substring(0, comma) : xff).trim();
		}
		return request.getRemoteAddr();
	}
}
