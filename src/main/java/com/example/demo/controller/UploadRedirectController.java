package com.example.demo.controller;

import java.time.Duration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import com.example.demo.service.FileStorageService;

import jakarta.servlet.http.HttpServletRequest;

/**
 * When files live on Cloudinary, "/uploads/..." links still work: after
 * {@code AuthInterceptor} has checked that the user may see the file, this sends the
 * browser to the (signed, for private files) Cloudinary URL. It only exists when
 * Cloudinary is configured; with local storage the static resource handler in
 * {@code WebConfig} serves the files.
 */
@Controller
@ConditionalOnExpression("!'${app.storage.cloudinary-url:}'.trim().isEmpty()")
public class UploadRedirectController {

	private final FileStorageService storage;

	public UploadRedirectController(FileStorageService storage) {
		this.storage = storage;
	}

	@GetMapping("/uploads/**")
	public ResponseEntity<Void> redirect(HttpServletRequest request) {
		String path = request.getRequestURI().substring(request.getContextPath().length());
		String target = storage.deliveryUrl(path);
		if (target == null) {
			return ResponseEntity.notFound().build();
		}
		return ResponseEntity.status(HttpStatus.FOUND).header(HttpHeaders.LOCATION, target)
				.cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate()).build();
	}
}
