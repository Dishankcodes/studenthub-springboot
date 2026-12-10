package com.example.demo.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Files on the server's own disk (the default; fine locally, but Render's disk is wiped on redeploy). */
class LocalUploadStore implements UploadStore {

	private final Path root;

	LocalUploadStore(Path root) {
		this.root = root;
	}

	Path resolve(String key) {
		Path p = root.resolve(key).normalize();
		if (!p.startsWith(root) || p.equals(root)) {
			throw new IllegalArgumentException("Invalid upload path");
		}
		return p;
	}

	@Override
	public void put(String key, InputStream data, long size) throws IOException {
		Path target = resolve(key);
		Files.createDirectories(target.getParent());
		Files.copy(data, target, StandardCopyOption.REPLACE_EXISTING);
	}

	@Override
	public byte[] get(String key) throws IOException {
		Path p = resolve(key);
		return Files.isRegularFile(p) ? Files.readAllBytes(p) : null;
	}

	@Override
	public void delete(String key) {
		try {
			Files.deleteIfExists(resolve(key));
		} catch (IOException | IllegalArgumentException ignored) {
			// best effort
		}
	}

	@Override
	public String deliveryUrl(String key) {
		return null;
	}
}
