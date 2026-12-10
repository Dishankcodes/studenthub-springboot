package com.example.demo.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Single place for saving uploaded files safely.
 *
 * - The original filename is sanitised (no path separators, no "..", no odd characters).
 * - Only whitelisted extensions are accepted per file kind (no .html/.svg/.js etc.).
 * - The final path is verified to stay inside the upload folder.
 *
 * Returned value is the public URL, e.g. "/uploads/profile/1700000000_photo.png".
 */
@Service
public class FileStorageService {

	public enum Kind {
		IMAGE(Set.of("png", "jpg", "jpeg", "gif", "webp")),
		VIDEO(Set.of("mp4", "webm", "mov", "mkv", "m4v")),
		DOCUMENT(Set.of("pdf", "doc", "docx", "ppt", "pptx", "xls", "xlsx", "txt", "zip")),
		PDF(Set.of("pdf")),
		IMAGE_OR_PDF(Set.of("png", "jpg", "jpeg", "gif", "webp", "pdf"));

		final Set<String> extensions;

		Kind(Set<String> extensions) {
			this.extensions = extensions;
		}
	}

	private final Path root;

	public FileStorageService(@Value("${app.upload-dir:uploads}") String uploadDir) {
		this.root = Path.of(uploadDir).toAbsolutePath().normalize();
	}

	public Path getRoot() {
		return root;
	}

	/** Resolves a sub-folder (e.g. "profile" or "lesson-videos/12") inside the upload root. */
	public Path dir(String subDir) throws IOException {
		Path dir = root.resolve(subDir).normalize();
		if (!dir.startsWith(root)) {
			throw new IllegalArgumentException("Invalid upload folder");
		}
		Files.createDirectories(dir);
		return dir;
	}

	/** Maps a public "/uploads/..." URL back to a file on disk (or null if outside the root). */
	public Path toPath(String publicUrl) {
		if (publicUrl == null || !publicUrl.startsWith("/uploads/")) {
			return null;
		}
		Path p = root.resolve(publicUrl.substring("/uploads/".length())).normalize();
		return p.startsWith(root) ? p : null;
	}

	public String store(MultipartFile file, String subDir, Kind kind) throws IOException {
		return store(file, subDir, kind, null);
	}

	public String store(MultipartFile file, String subDir, Kind kind, String prefix) throws IOException {
		if (file == null || file.isEmpty()) {
			throw new IllegalArgumentException("Please choose a file to upload");
		}
		String clean = sanitize(file.getOriginalFilename());
		String ext = extension(clean);
		if (!kind.extensions.contains(ext)) {
			throw new IllegalArgumentException("File type ." + ext + " is not allowed. Allowed: " + kind.extensions);
		}

		String name = (prefix != null ? prefix + "_" : "") + System.currentTimeMillis() + "_" + clean;
		Path dir = dir(subDir);
		Path target = dir.resolve(name).normalize();
		if (!target.startsWith(dir)) {
			throw new IllegalArgumentException("Invalid file name");
		}
		try (InputStream in = file.getInputStream()) {
			Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
		}
		String sub = subDir.replace('\\', '/');
		return "/uploads/" + (sub.endsWith("/") ? sub : sub + "/") + name;
	}

	public void deleteQuietly(String publicUrl) {
		Path p = toPath(publicUrl);
		if (p != null) {
			try {
				Files.deleteIfExists(p);
			} catch (IOException ignored) {
				// best effort
			}
		}
	}

	static String sanitize(String original) {
		String name = original == null ? "file" : original;
		// keep only the last path segment (browsers on Windows may send full paths)
		name = name.replace('\\', '/');
		name = name.substring(name.lastIndexOf('/') + 1);
		name = name.replaceAll("[^A-Za-z0-9._-]", "_").replaceAll("\\.{2,}", ".");
		name = name.replaceAll("^[.]+", "");
		if (name.isBlank()) {
			name = "file";
		}
		if (name.length() > 100) {
			String ext = extension(name);
			name = name.substring(0, 90) + (ext.isEmpty() ? "" : "." + ext);
		}
		return name;
	}

	static String extension(String name) {
		int dot = name.lastIndexOf('.');
		return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
	}
}
