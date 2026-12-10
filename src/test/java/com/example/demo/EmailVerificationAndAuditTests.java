package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.demo.Service.EmailService;
import com.example.demo.Service.PasswordService;
import com.example.demo.entity.AdminAuditLog;
import com.example.demo.entity.Student;
import com.example.demo.entity.Teacher;
import com.example.demo.enums.TeacherStatus;
import com.example.demo.repository.AdminAuditLogRepository;
import com.example.demo.repository.StudentRepository;
import com.example.demo.repository.TeacherRepository;

/** Student email verification, teacher OTP privacy, and the admin audit log. */
@SpringBootTest
@AutoConfigureMockMvc
class EmailVerificationAndAuditTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	StudentRepository studentRepo;

	@Autowired
	TeacherRepository teacherRepo;

	@Autowired
	AdminAuditLogRepository auditRepo;

	@Autowired
	PasswordService passwordService;

	@MockitoBean
	EmailService emailService;

	private String signUp(String email, MockHttpSession session) throws Exception {
		mvc.perform(post("/student-login").session(session).param("fullname", "New Student")
				.param("college", "Test College").param("email", email).param("password", "Secret#123")
				.param("emailVerified", "true")) // must be ignored
				.andExpect(redirectedUrl("/student-verify-email"));
		ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
		verify(emailService).sendVerificationCode(eq(email), anyString(), code.capture());
		return code.getValue();
	}

	@Test
	void newStudentMustConfirmEmailBeforeSigningIn() throws Exception {
		MockHttpSession signup = new MockHttpSession();
		String code = signUp("verify.me@demo.test", signup);
		assertThat(code).matches("\\d{6}");
		assertThat(studentRepo.findByEmail("verify.me@demo.test").orElseThrow().getEmailVerified()).isFalse();

		mvc.perform(get("/student-verify-email").session(signup)).andExpect(status().isOk())
				.andExpect(content().string(containsString("v***@demo.test")));

		// correct password, but not confirmed yet: no session, sent to the code page
		MockHttpSession login = new MockHttpSession();
		mvc.perform(post("/student-dashboard").session(login).param("email", "verify.me@demo.test")
				.param("password", "Secret#123").header("X-Forwarded-For", "192.0.2.50"))
				.andExpect(redirectedUrl("/student-verify-email?pending"));
		assertThat(login.getAttribute("studentId")).isNull();

		// the sign-in sent a newer code; take the latest one
		ArgumentCaptor<String> codes = ArgumentCaptor.forClass(String.class);
		verify(emailService, org.mockito.Mockito.times(2)).sendVerificationCode(eq("verify.me@demo.test"),
				anyString(), codes.capture());
		List<String> all = codes.getAllValues();
		String latest = all.get(all.size() - 1);

		String wrong = latest.equals("000000") ? "111111" : "000000";
		mvc.perform(post("/student-verify-email").session(login).param("code", wrong))
				.andExpect(model().attribute("error", containsString("Incorrect code")));

		mvc.perform(post("/student-verify-email").session(login).param("code", latest))
				.andExpect(redirectedUrl("/student-login?verified"));
		assertThat(studentRepo.findByEmail("verify.me@demo.test").orElseThrow().getEmailVerified()).isTrue();

		mvc.perform(post("/student-dashboard").session(new MockHttpSession()).param("email", "verify.me@demo.test")
				.param("password", "Secret#123").header("X-Forwarded-For", "192.0.2.50"))
				.andExpect(redirectedUrl("/student-dashboard"));
	}

	@Test
	void verifyPageNeedsAPendingSignUp() throws Exception {
		mvc.perform(get("/student-verify-email")).andExpect(redirectedUrl("/student-login"));
		mvc.perform(post("/student-verify-email").param("code", "123456")).andExpect(redirectedUrl("/student-login"));
	}

	@Test
	void resendIsCappedPerAddress() throws Exception {
		MockHttpSession session = new MockHttpSession();
		signUp("resend.me@demo.test", session); // send #1
		for (int i = 0; i < 4; i++) { // sends #2-#5
			mvc.perform(post("/student-verify-email/resend").session(session));
		}
		mvc.perform(post("/student-verify-email/resend").session(session))
				.andExpect(redirectedUrl("/student-verify-email"));
		verify(emailService, org.mockito.Mockito.times(5)).sendVerificationCode(eq("resend.me@demo.test"),
				anyString(), anyString());
	}

	@Test
	void passwordResetAlsoConfirmsTheEmail() throws Exception {
		Student s = new Student();
		s.setFullname("Unconfirmed");
		s.setEmail("unconfirmed@demo.test");
		s.setPassword(passwordService.hash("Old#12345"));
		s.setJoinedOn(LocalDate.now());
		s.setEmailVerified(false);
		studentRepo.save(s);

		MockHttpSession session = new MockHttpSession();
		mvc.perform(post("/student-forgot-password").session(session).param("email", "unconfirmed@demo.test")
				.header("X-Forwarded-For", "192.0.2.51"));
		ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
		verify(emailService).sendPasswordResetCode(eq("unconfirmed@demo.test"), anyString(), code.capture());

		mvc.perform(post("/student-reset-password").session(session).param("code", code.getValue())
				.param("password", "New#12345").param("confirmPassword", "New#12345"))
				.andExpect(redirectedUrl("/student-login?reset"));
		assertThat(studentRepo.findByEmail("unconfirmed@demo.test").orElseThrow().getEmailVerified()).isTrue();
	}

	@Test
	void teacherOtpDoesNotRevealWhichEmailsExist() throws Exception {
		Teacher t = new Teacher();
		t.setFirstname("Real");
		t.setLastname("Teacher");
		t.setEmail("real.teacher@demo.test");
		t.setPhoneno("9000000001");
		t.setPassword(passwordService.hash("Teach#123"));
		t.setStatus(TeacherStatus.ACTIVE);
		teacherRepo.save(t);

		MockHttpSession real = new MockHttpSession();
		mvc.perform(post("/teacher-send-otp").session(real).param("email", "real.teacher@demo.test")
				.header("X-Forwarded-For", "192.0.2.60")).andExpect(redirectedUrl("/teacher-otp"));
		verify(emailService).sendOtp(eq("real.teacher@demo.test"), anyString());

		MockHttpSession fake = new MockHttpSession();
		mvc.perform(post("/teacher-send-otp").session(fake).param("email", "nobody@demo.test")
				.header("X-Forwarded-For", "192.0.2.61")).andExpect(redirectedUrl("/teacher-otp"));
		verify(emailService, never()).sendOtp(eq("nobody@demo.test"), anyString());

		// even the code kept in the session cannot sign anyone in
		String sessionCode = (String) fake.getAttribute("OTP");
		mvc.perform(post("/teacher-verify-otp").session(fake).param("otp", sessionCode))
				.andExpect(redirectedUrl("/teacher-auth"));
		assertThat(fake.getAttribute("teacherId")).isNull();

		// resend for an unknown address mails nothing either
		MockHttpSession fake2 = new MockHttpSession();
		fake2.setAttribute("OTP_EMAIL", "nobody2@demo.test");
		fake2.setAttribute("OTP_UNKNOWN", true);
		mvc.perform(post("/teacher-resend-otp").session(fake2)).andExpect(redirectedUrl("/teacher-otp"));
		verify(emailService, never()).sendOtp(eq("nobody2@demo.test"), anyString());
	}

	@Test
	void adminChangesAndSignInsAreAudited() throws Exception {
		Teacher t = new Teacher();
		t.setFirstname("Audit");
		t.setLastname("Target");
		t.setEmail("audit.target@demo.test");
		t.setPhoneno("9000000002");
		t.setPassword("x");
		t.setStatus(TeacherStatus.ACTIVE);
		t = teacherRepo.save(t);

		MockHttpSession admin = new MockHttpSession();
		admin.setAttribute("adminEmail", "boss@demo.test");
		mvc.perform(post("/manage-instructor/status/" + t.getTeacherId()).session(admin).param("status", "BLOCKED")
				.param("returnTo", "/manage-teachers")).andExpect(status().is3xxRedirection());

		// not signed in: blocked, and nothing is recorded
		long before = auditRepo.count();
		mvc.perform(post("/manage-instructor/status/" + t.getTeacherId()).param("status", "ACTIVE"))
				.andExpect(status().isUnauthorized());
		assertThat(auditRepo.count()).isEqualTo(before);

		// failed sign-in is recorded with the typed email, never the password
		mvc.perform(post("/admin-dashboard").param("email", "intruder@demo.test").param("username", "x")
				.param("password", "guess-123").header("X-Forwarded-For", "192.0.2.70"));

		List<AdminAuditLog> all = auditRepo.findAll();
		AdminAuditLog change = all.stream().filter(a -> "boss@demo.test".equals(a.getAdminEmail())).findFirst()
				.orElseThrow();
		assertThat(change.getAction()).isEqualTo("Changed instructor status");
		assertThat(change.getDetails()).contains("status=BLOCKED").doesNotContain("returnTo");
		assertThat(change.getPath()).isEqualTo("/manage-instructor/status/" + t.getTeacherId());

		AdminAuditLog failed = all.stream().filter(a -> "Failed sign-in".equals(a.getAction())).findFirst()
				.orElseThrow();
		assertThat(failed.getAdminEmail()).isEqualTo("intruder@demo.test");
		assertThat(failed.getIp()).isEqualTo("192.0.2.70");
		assertThat(all).noneMatch(a -> a.getDetails() != null && a.getDetails().contains("guess-123"));

		mvc.perform(get("/admin-audit-log").session(admin).param("q", "instructor")).andExpect(status().isOk())
				.andExpect(content().string(containsString("Changed instructor status")));
		mvc.perform(get("/admin-audit-log")).andExpect(redirectedUrl("/admin-login"));
	}
}
