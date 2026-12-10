package com.example.demo.config;

import java.io.IOException;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Browser security headers on every response.
 *
 * The content security policy lists the only outside hosts the pages use (the
 * Bootstrap/icon CDNs and Google Fonts). Inline scripts and styles are still
 * allowed because the templates rely on them; even so, the policy stops pages
 * from loading scripts from anywhere else, posting forms to other sites, being
 * framed by other sites, or embedding plugins. Uploaded files get a stricter
 * policy from AuthInterceptor, which overrides this one.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class SecurityHeadersFilter extends OncePerRequestFilter {

	static final String CSP = String.join("; ",
			"default-src 'self'",
			"script-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net https://cdnjs.cloudflare.com https://code.jquery.com",
			"style-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net https://cdnjs.cloudflare.com https://fonts.googleapis.com",
			"font-src 'self' data: https://cdn.jsdelivr.net https://cdnjs.cloudflare.com https://fonts.gstatic.com",
			"img-src 'self' data: blob: https:",
			"media-src 'self' blob: https://res.cloudinary.com",
			"connect-src 'self'",
			"frame-src 'self' https://res.cloudinary.com",
			"frame-ancestors 'self'",
			"object-src 'none'",
			"base-uri 'self'",
			"form-action 'self'");

	@Override
	protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
			throws ServletException, IOException {
		res.setHeader("Content-Security-Policy", CSP);
		res.setHeader("X-Content-Type-Options", "nosniff");
		res.setHeader("X-Frame-Options", "SAMEORIGIN");
		res.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
		res.setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=(), payment=()");
		// HSTS only over HTTPS (Render terminates TLS and sets X-Forwarded-Proto)
		if (req.isSecure() || "https".equalsIgnoreCase(req.getHeader("X-Forwarded-Proto"))) {
			res.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
		}
		chain.doFilter(req, res);
	}
}
