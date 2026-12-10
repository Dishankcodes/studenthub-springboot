package com.example.demo.service;

/** Test-only access to package-private helpers of {@link NotificationService}. */
public final class NotificationServiceAccess {

	private NotificationServiceAccess() {
	}

	public static String safeLink(String link) {
		return NotificationService.safeLink(link);
	}
}
