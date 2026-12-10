package com.example.demo.config;

import java.io.IOException;
import java.net.URI;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Lightweight CSRF protection: state-changing requests (POST/PUT/PATCH/DELETE)
 * must come from this site. Browsers always send an Origin (or at least a
 * Referer) header on cross-site form posts and fetches, so a request whose
 * Origin/Referer host differs from our own host is rejected.
 *
 * Together with the SameSite=Lax session cookie (application.properties) this
 * stops other websites from submitting forms on behalf of a logged-in user.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SameOriginFilter extends OncePerRequestFilter {

	@Override
	protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
			throws ServletException, IOException {

		String method = req.getMethod();
		if ("GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method)) {
			chain.doFilter(req, res);
			return;
		}

		String source = req.getHeader("Origin");
		if (source == null || "null".equals(source)) {
			source = req.getHeader("Referer");
		}

		if (source != null && !sameHost(source, req)) {
			res.sendError(HttpServletResponse.SC_FORBIDDEN, "Cross-site request blocked");
			return;
		}
		chain.doFilter(req, res);
	}

	private boolean sameHost(String url, HttpServletRequest req) {
		try {
			URI uri = URI.create(url);
			String host = uri.getHost();
			if (host == null) {
				return false;
			}
			// Host header may be "example.com:8082"; behind a proxy use X-Forwarded-Host
			String expected = req.getHeader("X-Forwarded-Host");
			if (expected == null) {
				expected = req.getHeader("Host");
			}
			if (expected == null) {
				return true;
			}
			expected = expected.split(",")[0].trim();
			String expectedHost = expected.contains(":") && !expected.startsWith("[")
					? expected.substring(0, expected.lastIndexOf(':'))
					: expected;
			return host.equalsIgnoreCase(expectedHost);
		} catch (IllegalArgumentException e) {
			return false;
		}
	}
}
