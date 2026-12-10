package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.example.demo.entity.Admin;
import com.example.demo.repository.AdminRepository;
import com.example.demo.service.PasswordService;

/** Logins are kept in the database (Spring Session JDBC), so they survive a restart. */
@SpringBootTest(properties = {
		"spring.autoconfigure.exclude=",
		"spring.datasource.url=jdbc:h2:mem:sessions;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER,VALUE",
		"spring.session.jdbc.initialize-schema=embedded" })
@AutoConfigureMockMvc
class SessionPersistenceTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	AdminRepository adminRepo;

	@Autowired
	PasswordService passwords;

	@Test
	void adminLoginIsStoredInTheDatabase() throws Exception {
		Admin a = new Admin();
		a.setEmail("session-admin@test.local");
		a.setUsername("sessadmin");
		a.setPassword(passwords.hash("Session#123"));
		adminRepo.save(a);

		MvcResult login = mvc.perform(post("/admin-dashboard").param("email", "session-admin@test.local")
				.param("username", "sessadmin").param("password", "Session#123")
				.header("X-Forwarded-For", "198.18.0.5")).andExpect(redirectedUrl("/admin-dashboard")).andReturn();

		Cookie cookie = login.getResponse().getCookie("SESSION");
		assertThat(cookie).as("Spring Session cookie").isNotNull();
		String setCookie = String.join("; ", login.getResponse().getHeaders("Set-Cookie"));
		assertThat(setCookie).contains("HttpOnly").containsIgnoringCase("SameSite=Lax");

		Integer rows = jdbc.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION", Integer.class);
		assertThat(rows).isPositive();

		// the cookie alone (no in-memory session object) is enough to stay signed in
		mvc.perform(get("/admin-dashboard").cookie(cookie)).andExpect(status().isOk());

		// signing out removes the stored session
		mvc.perform(get("/admin-logout").cookie(cookie)).andExpect(redirectedUrl("/admin-login"));
		mvc.perform(get("/admin-dashboard").cookie(cookie)).andExpect(redirectedUrl("/admin-login"));
	}
}
