package com.example.demo.util;

import java.security.SecureRandom;
import java.time.Year;

/**
 * Generates unguessable, unique certificate numbers.
 *
 * The public /verify/{certNumber} page reveals the student's name and course, so a
 * predictable number (e.g. a millisecond timestamp) would let anyone enumerate issued
 * certificates and harvest that data. The random suffix below makes enumeration infeasible.
 *
 * Format: PREFIX-YEAR-XXXXXXXXXXXX  (12 Crockford base32 chars, no vowels, no 0/1/l to avoid confusion)
 */
public final class CertificateNumber {

	private static final SecureRandom RANDOM = new SecureRandom();
	private static final char[] ALPHABET = "ABCDEFGHJKMNPQRSTVWXYZ23456789".toCharArray();
	private static final int LENGTH = 12;

	private CertificateNumber() {
	}

	public static String generate(String prefix) {
		StringBuilder sb = new StringBuilder(prefix).append('-').append(Year.now().getValue()).append('-');
		for (int i = 0; i < LENGTH; i++) {
			sb.append(ALPHABET[RANDOM.nextInt(ALPHABET.length)]);
		}
		return sb.toString();
	}
}
