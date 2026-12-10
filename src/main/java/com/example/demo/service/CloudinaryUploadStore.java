package com.example.demo.service;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.cloudinary.Cloudinary;

/**
 * Files on Cloudinary, so they survive redeploys.
 *
 * Public folders (profile photos, teacher photos, course thumbnails) are normal Cloudinary
 * uploads. Everything else (lesson videos and notes, resumes, certificates, ...) is uploaded
 * as "authenticated": Cloudinary only serves it through a URL signed with the API secret,
 * and this app hands out that URL only after {@code AuthInterceptor} has checked access.
 */
class CloudinaryUploadStore implements UploadStore {

	private static final Logger log = LoggerFactory.getLogger(CloudinaryUploadStore.class);

	static final Set<String> PUBLIC_FOLDERS = Set.of("course-thumbnails", "profile", "teacher");
	private static final Set<String> IMAGE = Set.of("png", "jpg", "jpeg", "gif", "webp");
	private static final Set<String> VIDEO = Set.of("mp4", "webm", "mov", "mkv", "m4v");
	/** Above this, videos go up in chunks (Cloudinary rejects single requests over 100 MB). */
	private static final long CHUNKED_ABOVE = 20L * 1024 * 1024;

	private final Cloudinary cloudinary;
	private final String folder;
	/** Created on first download only (reading certificate backgrounds and signatures). */
	private volatile HttpClient http;

	CloudinaryUploadStore(Cloudinary cloudinary, String folder) {
		this.cloudinary = cloudinary;
		cloudinary.config.analytics = false; // no "?_a=..." usage tracking on delivery URLs
		this.folder = folder == null || folder.isBlank() ? "" : folder.replaceAll("^/+|/+$", "") + "/";
	}

	/** How one key maps onto Cloudinary. */
	record Asset(String publicId, String resourceType, String type, String format) {
	}

	Asset asset(String key) {
		String ext = FileStorageService.extension(key);
		String top = key.contains("/") ? key.substring(0, key.indexOf('/')) : key;
		String resourceType = IMAGE.contains(ext) ? "image" : VIDEO.contains(ext) ? "video" : "raw";
		String type = PUBLIC_FOLDERS.contains(top) ? "upload" : "authenticated";
		boolean raw = resourceType.equals("raw");
		// images and videos: Cloudinary keeps the extension as the format, not in the id
		String id = folder + (raw || ext.isEmpty() ? key : key.substring(0, key.length() - ext.length() - 1));
		return new Asset(id, resourceType, type, raw ? null : ext.toLowerCase(Locale.ROOT));
	}

	@Override
	public void put(String key, InputStream data, long size) throws IOException {
		Asset a = asset(key);
		Map<String, Object> options = new HashMap<>();
		options.put("public_id", a.publicId());
		options.put("resource_type", a.resourceType());
		options.put("type", a.type());
		options.put("overwrite", true);
		options.put("invalidate", true);

		// the SDK uploads files (and chunks them) best from disk
		Path tmp = Files.createTempFile("upload-", "." + (a.format() != null ? a.format() : "bin"));
		try {
			Files.copy(data, tmp, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			if (a.resourceType().equals("video") && Files.size(tmp) > CHUNKED_ABOVE) {
				cloudinary.uploader().uploadLarge(tmp.toFile(), options);
			} else {
				cloudinary.uploader().upload(tmp.toFile(), options);
			}
		} catch (RuntimeException e) {
			throw new IOException("Upload to Cloudinary failed: " + e.getMessage(), e);
		} finally {
			Files.deleteIfExists(tmp);
		}
	}

	@Override
	public byte[] get(String key) throws IOException {
		HttpRequest req = HttpRequest.newBuilder(URI.create(deliveryUrl(key))).timeout(Duration.ofSeconds(30))
				.GET().build();
		try {
			HttpResponse<byte[]> res = http().send(req, HttpResponse.BodyHandlers.ofByteArray());
			return res.statusCode() == 200 ? res.body() : null;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException("Interrupted while downloading " + key, e);
		}
	}

	private HttpClient http() {
		HttpClient c = http;
		if (c == null) {
			synchronized (this) {
				if (http == null) {
					http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
							.followRedirects(HttpClient.Redirect.NORMAL).build();
				}
				c = http;
			}
		}
		return c;
	}

	@Override
	public void delete(String key) {
		Asset a = asset(key);
		try {
			cloudinary.uploader().destroy(a.publicId(),
					new HashMap<>(Map.of("resource_type", a.resourceType(), "type", a.type(), "invalidate", true)));
		} catch (Exception e) {
			log.warn("Could not delete {} from Cloudinary: {}", key, e.getMessage());
		}
	}

	@Override
	public String deliveryUrl(String key) {
		Asset a = asset(key);
		return cloudinary.url().secure(true).resourceType(a.resourceType()).type(a.type())
				.signed(a.type().equals("authenticated")).format(a.format()).generate(a.publicId());
	}
}
