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
import org.springframework.test.web.servlet.MvcResult;

import com.example.demo.Service.EmailService;
import com.example.demo.Service.PasswordService;
import com.example.demo.entity.Student;
import com.example.demo.repository.StudentRepository;
import com.example.demo.util.Pager;

/** Student forgot-password flow and the paged admin lists. */
@SpringBootTest
@AutoConfigureMockMvc
class PasswordResetAndPagingTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	StudentRepository studentRepo;

	@Autowired
	PasswordService passwordService;

	@MockitoBean
	EmailService emailService;

	private Student newStudent(String email, String college) {
		Student s = new Student();
		s.setFullname("Reset Tester");
		s.setEmail(email);
		s.setCollege(college);
		s.setInterests("");
		s.setPassword(passwordService.hash("OldPass#1"));
		s.setJoinedOn(LocalDate.now());
		return studentRepo.save(s);
	}

	@Test
	void studentCanResetPasswordWithMailedCode() throws Exception {
		newStudent("reset.me@demo.test", "Reset College");
		MockHttpSession session = new MockHttpSession();

		mvc.perform(get("/student-forgot-password")).andExpect(status().isOk());

		mvc.perform(post("/student-forgot-password").session(session).param("email", "Reset.Me@demo.test")
				.header("X-Forwarded-For", "198.51.100.10")).andExpect(redirectedUrl("/student-reset-password"));

		ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
		verify(emailService).sendPasswordResetCode(eq("reset.me@demo.test"), anyString(), code.capture());
		assertThat(code.getValue()).matches("\\d{6}");

		mvc.perform(get("/student-reset-password").session(session)).andExpect(status().isOk())
				.andExpect(content().string(containsString("r***@demo.test")));

		String wrong = code.getValue().equals("000000") ? "111111" : "000000";
		mvc.perform(post("/student-reset-password").session(session).param("code", wrong)
				.param("password", "NewPass#2").param("confirmPassword", "NewPass#2"))
				.andExpect(model().attribute("error", containsString("Incorrect code")));

		mvc.perform(post("/student-reset-password").session(session).param("code", code.getValue())
				.param("password", "NewPass#2").param("confirmPassword", "Mismatch#2"))
				.andExpect(model().attribute("error", containsString("do not match")));

		mvc.perform(post("/student-reset-password").session(session).param("code", code.getValue())
				.param("password", "NewPass#2").param("confirmPassword", "NewPass#2"))
				.andExpect(redirectedUrl("/student-login?reset"));

		Student after = studentRepo.findByEmail("reset.me@demo.test").orElseThrow();
		assertThat(passwordService.matches("NewPass#2", after.getPassword())).isTrue();

		// the code is single-use
		MockHttpSession again = new MockHttpSession();
		again.setAttribute("resetEmail", "reset.me@demo.test");
		mvc.perform(post("/student-reset-password").session(again).param("code", code.getValue())
				.param("password", "Other#3x").param("confirmPassword", "Other#3x"))
				.andExpect(model().attribute("error", containsString("expired or is not valid")));
	}

	@Test
	void unknownEmailLooksTheSameAndSendsNothing() throws Exception {
		mvc.perform(post("/student-forgot-password").param("email", "nobody@demo.test")
				.header("X-Forwarded-For", "198.51.100.11")).andExpect(redirectedUrl("/student-reset-password"));
		verify(emailService, never()).sendPasswordResetCode(eq("nobody@demo.test"), anyString(), anyString());
	}

	@Test
	void resetPageNeedsARequestFirst() throws Exception {
		mvc.perform(get("/student-reset-password")).andExpect(redirectedUrl("/student-forgot-password"));
	}

	@Test
	void forgotPasswordIsRateLimited() throws Exception {
		for (int i = 0; i < 5; i++) {
			mvc.perform(post("/student-forgot-password").param("email", "flood" + i + "@demo.test")
					.header("X-Forwarded-For", "198.51.100.12"));
		}
		mvc.perform(post("/student-forgot-password").param("email", "flood9@demo.test")
				.header("X-Forwarded-For", "198.51.100.12"))
				.andExpect(model().attribute("error", containsString("Too many attempts")));
	}

	@Test
	void adminStudentListIsPagedAndFiltered() throws Exception {
		for (int i = 0; i < 25; i++) {
			newStudent("pager" + i + "@demo.test", "Pager Test University");
		}
		MockHttpSession admin = new MockHttpSession();
		admin.setAttribute("adminEmail", "admin@demo.test");

		MvcResult first = mvc.perform(get("/manage-students").session(admin).param("college", "pager test"))
				.andExpect(status().isOk()).andReturn();
		Pager pager = (Pager) first.getModelAndView().getModel().get("pager");
		assertThat(pager.getTotalElements()).isEqualTo(25);
		assertThat((List<?>) first.getModelAndView().getModel().get("students")).hasSize(Pager.DEFAULT_SIZE);
		assertThat(pager.isHasNext()).isTrue();
		assertThat(pager.url(1)).contains("college=pager").contains("page=1");

		MvcResult second = mvc.perform(get("/manage-students").session(admin).param("college", "pager test")
				.param("page", "1")).andExpect(status().isOk()).andReturn();
		assertThat((List<?>) second.getModelAndView().getModel().get("students")).hasSize(5);

		// a page past the end (e.g. after deleting its last row) goes to the real last page
		mvc.perform(get("/manage-students").session(admin).param("college", "pager test").param("page", "9"))
				.andExpect(redirectedUrl("/manage-students?college=pager%20test&page=1"));

		mvc.perform(get("/manage-students").session(admin).param("q", "no-such-student-xyz"))
				.andExpect(status().isOk()).andExpect(content().string(containsString("No students found")));
	}

	@Test
	void otherAdminListsRenderWithFilters() throws Exception {
		MockHttpSession admin = new MockHttpSession();
		admin.setAttribute("adminEmail", "admin@demo.test");
		mvc.perform(get("/manage-teachers").session(admin).param("status", "BLOCKED").param("q", "a"))
				.andExpect(status().isOk());
		mvc.perform(get("/manage-teachers").session(admin).param("status", "")).andExpect(status().isOk());
		mvc.perform(get("/manage-courses").session(admin).param("type", "paid").param("status", "PUBLISHED")
				.param("page", "3")).andExpect(status().isOk());
	}

	@Test
	void returnToCannotLeaveTheList() {
		assertThat(Pager.safeReturn("/manage-students?page=2&q=a", "/manage-students"))
				.isEqualTo("/manage-students?page=2&q=a");
		assertThat(Pager.safeReturn("https://evil.example", "/manage-students")).isEqualTo("/manage-students");
		assertThat(Pager.safeReturn("//evil.example", "/manage-students")).isEqualTo("/manage-students");
		assertThat(Pager.safeReturn("/manage-students-x", "/manage-students")).isEqualTo("/manage-students");
		assertThat(Pager.safeReturn(null, "/manage-courses")).isEqualTo("/manage-courses");
	}
}
