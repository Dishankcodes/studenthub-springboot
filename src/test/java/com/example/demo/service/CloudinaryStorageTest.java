package com.example.demo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.cloudinary.Cloudinary;

/** How files map onto Cloudinary, and that the storage service goes through its store. No network. */
class CloudinaryStorageTest {

	private final CloudinaryUploadStore cloud = new CloudinaryUploadStore(
			new Cloudinary("cloudinary://123456:test-secret@demo-cloud"), "eduplatform");

	@Test
	void publicImagesAreNormalUploads() {
		var a = cloud.asset("profile/student_1_1700_me.png");
		assertThat(a.publicId()).isEqualTo("eduplatform/profile/student_1_1700_me");
		assertThat(a.resourceType()).isEqualTo("image");
		assertThat(a.type()).isEqualTo("upload");
		assertThat(a.format()).isEqualTo("png");

		String url = cloud.deliveryUrl("profile/student_1_1700_me.png");
		assertThat(url).startsWith("https://res.cloudinary.com/demo-cloud/image/upload/")
				.endsWith("eduplatform/profile/student_1_1700_me.png").doesNotContain("/s--");
	}

	@Test
	void privateFilesNeedASignedUrl() {
		var video = cloud.asset("lesson-videos/12/1700_intro.mp4");
		assertThat(video.resourceType()).isEqualTo("video");
		assertThat(video.type()).isEqualTo("authenticated");
		assertThat(cloud.deliveryUrl("lesson-videos/12/1700_intro.mp4"))
				.startsWith("https://res.cloudinary.com/demo-cloud/video/authenticated/s--");

		// documents (PDF included) are raw files and keep their extension in the id
		var pdf = cloud.asset("certificates/student-3/course-4/certificate.pdf");
		assertThat(pdf.resourceType()).isEqualTo("raw");
		assertThat(pdf.publicId()).isEqualTo("eduplatform/certificates/student-3/course-4/certificate.pdf");
		assertThat(pdf.format()).isNull();
		assertThat(cloud.deliveryUrl("certificates/student-3/course-4/certificate.pdf"))
				.contains("/raw/authenticated/s--").endsWith("certificate.pdf");
	}

	@Test
	void storageServiceUsesTheStoreAndKeepsUploadsUrls() throws Exception {
		Map<String, byte[]> files = new HashMap<>();
		UploadStore memory = new UploadStore() {
			public void put(String key, InputStream data, long size) throws java.io.IOException {
				files.put(key, data.readAllBytes());
			}

			public byte[] get(String key) {
				return files.get(key);
			}

			public void delete(String key) {
				files.remove(key);
			}

			public String deliveryUrl(String key) {
				return "https://cdn.example/" + key;
			}
		};
		FileStorageService s = new FileStorageService("unused-dir", memory);
		assertThat(s.isRemote()).isTrue();

		String url = s.store(new MockMultipartFile("f", "My CV.pdf", "application/pdf", "pdf!".getBytes()),
				"resumes/7", FileStorageService.Kind.DOCUMENT);
		assertThat(url).startsWith("/uploads/resumes/7/").endsWith("_My_CV.pdf");
		assertThat(s.read(url)).isEqualTo("pdf!".getBytes());
		assertThat(s.deliveryUrl(url)).isEqualTo("https://cdn.example/" + url.substring("/uploads/".length()));

		String cert = s.save("certificates/student-7/course-1", "certificate.pdf", new byte[] { 1, 2, 3 });
		assertThat(cert).isEqualTo("/uploads/certificates/student-7/course-1/certificate.pdf");
		assertThat(s.read("uploads/certificates/student-7/course-1/certificate.pdf")).containsExactly(1, 2, 3);

		s.deleteQuietly(url);
		assertThat(s.read(url)).isNull();

		// nothing outside /uploads, and no way to climb out of it
		assertThat(s.read("/uploads/../application.properties")).isNull();
		assertThat(s.read("/etc/passwd")).isNull();
		assertThat(s.deliveryUrl("/uploads/a/./b.png")).isNull();
		assertThatThrownBy(() -> s.save("../outside", "x.pdf", new byte[0]))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> s.store(new MockMultipartFile("f", "x.png", "image/png", new byte[] { 1 }),
				"profile/../..", FileStorageService.Kind.IMAGE)).isInstanceOf(IllegalArgumentException.class);
		assertThat(files).doesNotContainKey("../outside/x.pdf");
		new ByteArrayInputStream(new byte[0]).close();
	}
}
