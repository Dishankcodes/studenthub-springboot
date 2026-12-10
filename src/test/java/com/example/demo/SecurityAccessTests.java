package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.example.demo.Service.PasswordService;
import com.example.demo.entity.Student;
import com.example.demo.repository.StudentRepository;

/**
 * Regression tests for the security fixes: login enforcement, the removed
 * teacher backdoor, cross-site POST blocking, upload access, and safe
 * student registration (hashing + no account overwrite).
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityAccessTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	StudentRepository studentRepo;

	@Autowired
	PasswordService passwordService;

	@Test
	void publicPagesAreOpen() throws Exception {
		mvc.perform(get("/student-login")).andExpect(status().isOk());
		mvc.perform(get("/admin-login")).andExpect(status().isOk());
		mvc.perform(get("/teacher-auth")).andExpect(status().isOk());
	}

	@Test
	void teacherAreaRequiresLogin() throws Exception {
		mvc.perform(get("/teacher-dashboard")).andExpect(redirectedUrl("/teacher-auth"));
		mvc.perform(get("/teacher-course")).andExpect(redirectedUrl("/teacher-auth"));
		mvc.perform(post("/teacher/lesson/video").param("lessonId", "1")).andExpect(status().isUnauthorized());
	}

	@Test
	void teacherBackdoorIsGone() throws Exception {
		MockHttpSession session = new MockHttpSession();
		mvc.perform(get("/test-teacher-login").session(session));
		assertThat(session.getAttribute("teacherId")).isNull();
	}

	@Test
	void adminAreaRequiresLogin() throws Exception {
		mvc.perform(get("/admin-chat")).andExpect(redirectedUrl("/admin-login"));
		mvc.perform(get("/admin-student-dashboard").param("id", "1")).andExpect(redirectedUrl("/admin-login"));
		mvc.perform(post("/admin/give-certificate").param("appId", "1").param("templateId", "1"))
				.andExpect(status().isUnauthorized());
		mvc.perform(post("/manage-instructor/status/1").param("status", "BLOCKED"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void studentAreaRequiresLogin() throws Exception {
		mvc.perform(get("/student-dashboard")).andExpect(redirectedUrl("/student-login"));
		mvc.perform(post("/connection/cancel").param("id", "1")).andExpect(status().isUnauthorized());
	}

	@Test
	void studentCannotOpenAdminOrTeacherPages() throws Exception {
		MockHttpSession student = new MockHttpSession();
		student.setAttribute("studentId", 999);
		mvc.perform(get("/admin-dashboard").session(student)).andExpect(redirectedUrl("/admin-login"));
		mvc.perform(get("/teacher-dashboard").session(student)).andExpect(redirectedUrl("/teacher-auth"));
	}

	@Test
	void crossSitePostIsBlocked() throws Exception {
		mvc.perform(post("/student-dashboard").param("email", "a@b.c").param("password", "x")
				.header("Origin", "https://evil.example").header("Host", "localhost"))
				.andExpect(status().isForbidden());
	}

	@Test
	void repeatedFailedLoginsAreRateLimited() throws Exception {
		// Unique forwarded IP so this test's failures don't affect other tests (which use 127.0.0.1).
		String ip = "203.0.113.77";
		for (int i = 0; i < 5; i++) {
			mvc.perform(post("/student-dashboard").header("X-Forwarded-For", ip)
					.param("email", "nobody@example.com").param("password", "wrong-" + i))
					.andExpect(model().attribute("loginError", "Invalid email or password"));
		}
		// The 6th attempt from that IP is locked out, even with a different (still wrong) password.
		mvc.perform(post("/student-dashboard").header("X-Forwarded-For", ip)
				.param("email", "nobody@example.com").param("password", "wrong-again"))
				.andExpect(model().attribute("loginError", containsString("Too many attempts")));
	}

	@Test
	void privateUploadsAreNotPublic() throws Exception {
		mvc.perform(get("/uploads/resumes/1/cv.pdf")).andExpect(status().isForbidden());
		mvc.perform(get("/uploads/lesson-videos/1/video.mp4")).andExpect(status().isForbidden());
		mvc.perform(get("/uploads/certificate-templates/t.png")).andExpect(status().isForbidden());
	}

	@Test
	void registrationHashesPasswordAndCannotOverwriteAccounts() throws Exception {
		Student victim = new Student();
		victim.setFullname("Victim");
		victim.setEmail("victim@example.com");
		victim.setPassword(passwordService.hash("victim-pass"));
		victim = studentRepo.save(victim);

		mvc.perform(post("/student-login").param("studid", String.valueOf(victim.getStudid()))
				.param("fullname", "Attacker").param("email", "attacker@example.com").param("password", "attacker-pass"))
				.andExpect(status().is3xxRedirection());

		Student reloaded = studentRepo.findById(victim.getStudid()).orElseThrow();
		assertThat(reloaded.getEmail()).isEqualTo("victim@example.com");

		Student attacker = studentRepo.findByEmail("attacker@example.com").orElseThrow();
		assertThat(attacker.getStudid()).isNotEqualTo(victim.getStudid());
		assertThat(attacker.getPassword()).startsWith("$2").isNotEqualTo("attacker-pass");

		// a new account must confirm its email before the first sign-in
		assertThat(attacker.getEmailVerified()).isFalse();
		MockHttpSession session = new MockHttpSession();
		mvc.perform(post("/student-dashboard").session(session).param("email", "attacker@example.com")
				.param("password", "attacker-pass")).andExpect(redirectedUrl("/student-verify-email?pending"));
		assertThat(session.getAttribute("studentId")).isNull();
	}

	@Test
	void legacyPlainTextPasswordStillLogsInAndIsUpgraded() throws Exception {
		Student old = new Student();
		old.setFullname("Old");
		old.setEmail("old@example.com");
		old.setPassword("plain-old");
		old = studentRepo.save(old);

		mvc.perform(post("/student-dashboard").param("email", "old@example.com").param("password", "plain-old"))
				.andExpect(redirectedUrl("/student-dashboard"));

		assertThat(studentRepo.findById(old.getStudid()).orElseThrow().getPassword()).startsWith("$2");
	}
}
