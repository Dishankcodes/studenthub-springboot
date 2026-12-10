package com.example.demo.service;

import java.io.IOException;
import java.io.InputStream;

/**
 * Where uploaded files physically live. A file is addressed by its key: the part of its
 * "/uploads/..." URL after "/uploads/", e.g. "lesson-videos/12/1700000000_intro.mp4".
 */
interface UploadStore {

	void put(String key, InputStream data, long size) throws IOException;

	/** The file's bytes, or null if it does not exist. */
	byte[] get(String key) throws IOException;

	void delete(String key);

	/**
	 * Where a browser should be sent to fetch the file, or null when this app serves it
	 * itself (local disk).
	 */
	String deliveryUrl(String key);
}
