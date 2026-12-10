package com.example.demo.Service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class FileStorageServiceTest {

	@TempDir
	Path tmp;

	@Test
	void sanitizeStripsPathsAndOddCharacters() {
		assertThat(FileStorageService.sanitize("../../etc/passwd")).isEqualTo("passwd");
		assertThat(FileStorageService.sanitize("C:\\Users\\me\\cv final.pdf")).isEqualTo("cv_final.pdf");
		assertThat(FileStorageService.sanitize("<img src=x onerror=alert(1)>.pdf")).doesNotContain("<", ">");
		assertThat(FileStorageService.sanitize("..")).isEqualTo("file");
	}

	@Test
	void storesAllowedFileInsideRoot() throws Exception {
		FileStorageService s = new FileStorageService(tmp.toString());
		String url = s.store(new MockMultipartFile("f", "../../photo.png", "image/png", new byte[] { 1 }), "profile",
				FileStorageService.Kind.IMAGE);

		assertThat(url).startsWith("/uploads/profile/").endsWith("_photo.png");
		Path stored = s.toPath(url);
		assertThat(stored).isNotNull();
		assertThat(stored.startsWith(tmp)).isTrue();
		assertThat(Files.exists(stored)).isTrue();
	}

	@Test
	void rejectsDangerousTypes() {
		FileStorageService s = new FileStorageService(tmp.toString());
		assertThatThrownBy(() -> s.store(new MockMultipartFile("f", "x.html", "text/html", new byte[] { 1 }),
				"profile", FileStorageService.Kind.IMAGE)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> s.store(new MockMultipartFile("f", "x.svg", "image/svg+xml", new byte[] { 1 }),
				"profile", FileStorageService.Kind.IMAGE)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void toPathRejectsTraversal() {
		FileStorageService s = new FileStorageService(tmp.toString());
		assertThat(s.toPath("/uploads/../../secret.txt")).isNull();
		assertThat(s.toPath("/etc/passwd")).isNull();
	}
}
