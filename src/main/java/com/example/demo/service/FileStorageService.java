package com.example.demo.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.cloudinary.Cloudinary;

/**
 * Single place for saving uploaded files safely.
 *
 * - The original filename is sanitised (no path separators, no "..", no odd characters).
 * - Only whitelisted extensions are accepted per file kind (no .html/.svg/.js etc.).
 * - The final path is verified to stay inside the upload area.
 *
 * Files are always referred to by their app URL, e.g. "/uploads/profile/1700000000_photo.png".
 * Where the bytes live depends on configuration: Cloudinary when CLOUDINARY_URL is set,
 * otherwise the local upload folder.
 */
@Service
public class FileStorageService {

	private static final Logger log = LoggerFactory.getLogger(FileStorageService.class);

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
	private final UploadStore store;

	@Autowired
	public FileStorageService(@Value("${app.upload-dir:uploads}") String uploadDir,
			@Value("${app.storage.cloudinary-url:}") String cloudinaryUrl,
			@Value("${app.storage.cloudinary-folder:eduplatform}") String cloudinaryFolder) {
		this.root = Path.of(uploadDir).toAbsolutePath().normalize();
		if (cloudinaryUrl != null && !cloudinaryUrl.isBlank()) {
			Cloudinary cloudinary = new Cloudinary(cloudinaryUrl.trim());
			this.store = new CloudinaryUploadStore(cloudinary, cloudinaryFolder);
			log.info("Uploads are stored on Cloudinary (cloud '{}', folder '{}')", cloudinary.config.cloudName,
					cloudinaryFolder);
		} else {
			this.store = new LocalUploadStore(root);
			log.info("Uploads are stored on local disk in {}", root);
		}
	}

	/** Local-disk storage in the given folder. */
	public FileStorageService(String uploadDir) {
		this(uploadDir, "", "");
	}

	/** For tests: any store. */
	FileStorageService(String uploadDir, UploadStore store) {
		this.root = Path.of(uploadDir).toAbsolutePath().normalize();
		this.store = store;
	}

	/** True when files live on Cloudinary rather than this server's disk. */
	public boolean isRemote() {
		return !(store instanceof LocalUploadStore);
	}

	/** The local upload folder (only used when files are stored on disk). */
	public Path getRoot() {
		return root;
	}

	/** Maps a public "/uploads/..." URL to a file on local disk (or null if invalid). Local storage only. */
	public Path toPath(String publicUrl) {
		String key = keyOf(publicUrl);
		if (key == null) {
			return null;
		}
		Path p = root.resolve(key).normalize();
		return p.startsWith(root) ? p : null;
	}

	/** Where a browser should be redirected to fetch this file, or null when this app serves it. */
	public String deliveryUrl(String publicUrl) {
		String key = keyOf(publicUrl);
		return key == null ? null : store.deliveryUrl(key);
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
		String key = key(subDir, name);
		try (InputStream in = file.getInputStream()) {
			store.put(key, in, file.getSize());
		}
		return "/uploads/" + key;
	}

	/** Saves generated content (e.g. a certificate PDF), replacing any file with the same name. */
	public String save(String subDir, String fileName, byte[] data) throws IOException {
		String key = key(subDir, sanitize(fileName));
		store.put(key, new java.io.ByteArrayInputStream(data), data.length);
		return "/uploads/" + key;
	}

	/** The bytes of an uploaded file, or null if the URL is invalid or the file is missing. */
	public byte[] read(String publicUrl) {
		String key = keyOf(publicUrl);
		if (key == null) {
			return null;
		}
		try {
			return store.get(key);
		} catch (IOException | RuntimeException e) {
			log.warn("Could not read {}: {}", publicUrl, e.getMessage());
			return null;
		}
	}

	public void deleteQuietly(String publicUrl) {
		String key = keyOf(publicUrl);
		if (key != null) {
			store.delete(key);
		}
	}

	/** Builds a storage key from a folder like "lesson-videos/12" and a clean file name. */
	private static String key(String subDir, String name) {
		String sub = subDir == null ? "" : subDir.replace('\\', '/').replaceAll("^/+|/+$", "");
		if (sub.isEmpty() || !sub.matches("[A-Za-z0-9._/-]+") || ("/" + sub + "/").contains("/../")
				|| ("/" + sub + "/").contains("/./")) {
			throw new IllegalArgumentException("Invalid upload folder");
		}
		return sub + "/" + name;
	}

	/** "/uploads/a/b.png" to "a/b.png"; null for anything else or anything that tries to escape. */
	static String keyOf(String publicUrl) {
		if (publicUrl == null) {
			return null;
		}
		String url = publicUrl.startsWith("uploads/") ? "/" + publicUrl : publicUrl; // legacy rows
		if (!url.startsWith("/uploads/")) {
			return null;
		}
		String key = url.substring("/uploads/".length());
		int q = key.indexOf('?');
		if (q >= 0) {
			key = key.substring(0, q);
		}
		if (key.isEmpty() || key.contains("\\") || key.startsWith("/") || ("/" + key + "/").contains("/../")
				|| ("/" + key + "/").contains("/./") || key.contains("//")) {
			return null;
		}
		return key;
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
