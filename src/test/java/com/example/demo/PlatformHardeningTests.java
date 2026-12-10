package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.demo.entity.InternshipApplication;
import com.example.demo.entity.Internships;
import com.example.demo.entity.Student;
import com.example.demo.entity.StudentNotification;
import com.example.demo.enums.ApplicationStatus;
import com.example.demo.repository.ApplicationRepository;
import com.example.demo.repository.InternshipRepository;
import com.example.demo.repository.StudentNotificationRepository;
import com.example.demo.repository.StudentRepository;
import com.example.demo.service.EmailService;
import com.example.demo.service.PasswordService;

/** Security headers, page metadata, paged internship lists and student notifications. */
@SpringBootTest
@AutoConfigureMockMvc
class PlatformHardeningTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	StudentRepository studentRepo;

	@Autowired
	InternshipRepository internshipRepo;

	@Autowired
	ApplicationRepository applicationRepo;

	@Autowired
	StudentNotificationRepository notificationRepo;

	@Autowired
	PasswordService passwordService;

	@MockitoBean
	EmailService emailService;

	private static MockHttpSession admin() {
		MockHttpSession s = new MockHttpSession();
		s.setAttribute("adminEmail", "admin@demo.test");
		s.setAttribute("adminUsername", "Admin");
		return s;
	}

	private static MockHttpSession student(Student st) {
		MockHttpSession s = new MockHttpSession();
		s.setAttribute("studentId", st.getStudid());
		s.setAttribute("studentEmail", st.getEmail());
		return s;
	}

	private Student newStudent(String email, String name) {
		Student s = new Student();
		s.setFullname(name);
		s.setEmail(email);
		s.setCollege("Hardening College");
		s.setInterests("");
		s.setPassword(passwordService.hash("Secret#123"));
		s.setJoinedOn(LocalDate.now());
		return studentRepo.save(s);
	}

	private Internships newInternship(String title, String location) {
		Internships i = new Internships();
		i.setTitle(title);
		i.setRole("Developer");
		i.setType("Remote");
		i.setLocation(location);
		i.setSkills("Java");
		i.setDuration("3 months");
		i.setDescription("Test internship");
		i.setHasTest(false);
		return internshipRepo.save(i);
	}

	private InternshipApplication apply(Student s, Internships i) {
		InternshipApplication a = new InternshipApplication();
		a.setStudent(s);
		a.setInternship(i);
		a.setStatus(ApplicationStatus.APPLIED);
		a.setFullName(s.getFullname());
		a.setEmail(s.getEmail());
		return applicationRepo.save(a);
	}

	@Test
	void everyPageGetsSecurityHeaders() throws Exception {
		mvc.perform(get("/about")).andExpect(status().isOk())
				.andExpect(header().string("Content-Security-Policy", containsString("object-src 'none'")))
				.andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'self'")))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().string("X-Frame-Options", "SAMEORIGIN"))
				.andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
				.andExpect(header().doesNotExist("Strict-Transport-Security"));

		// HSTS only when the request reached us over HTTPS (Render terminates TLS at its proxy)
		mvc.perform(get("/about").header("X-Forwarded-Proto", "https"))
				.andExpect(header().string("Strict-Transport-Security", containsString("max-age=")));
	}

	@Test
	void publicPagesAreIndexableAndPrivatePagesAreNot() throws Exception {
		mvc.perform(get("/about")).andExpect(content().string(containsString("<title>About | EduPlatform</title>")))
				.andExpect(content().string(containsString("<meta name=\"description\"")))
				.andExpect(content().string(containsString("content=\"index, follow\"")))
				.andExpect(content().string(containsString("property=\"og:title\"")));

		mvc.perform(get("/manage-students").session(admin())).andExpect(status().isOk())
				.andExpect(content().string(containsString("<title>Students | EduPlatform Admin</title>")))
				.andExpect(content().string(containsString("content=\"noindex, nofollow\"")))
				.andExpect(content().string(not(containsString("og:title"))));

		mvc.perform(get("/robots.txt")).andExpect(status().isOk())
				.andExpect(content().string(containsString("Disallow: /")));
	}

	@Test
	void sharedSidebarMarksTheCurrentPage() throws Exception {
		String html = mvc.perform(get("/manage-students").session(admin())).andReturn().getResponse()
				.getContentAsString();
		assertThat(html).containsPattern("href=\"/manage-students\"[^>]*aria-current=\"page\"")
				.containsPattern("href=\"/manage-students\"[^>]*class=\"active\"");
		assertThat(html).doesNotContainPattern("href=\"/manage-courses\"[^>]*aria-current");
		assertThat(html).contains("href=\"/admin-audit-log\"").contains("href=\"/admin-logout\"");
	}

	@Test
	void internshipListIsPagedAndSearchable() throws Exception {
		for (int n = 0; n < 23; n++) {
			newInternship("Paging Intern " + n, n % 2 == 0 ? "Pune" : "Delhi");
		}
		mvc.perform(get("/manage-internships").session(admin()).param("keyword", "paging intern"))
				.andExpect(status().isOk())
				.andExpect(model().attribute("internships", org.hamcrest.Matchers.hasSize(20)))
				.andExpect(content().string(containsString("of <strong>23</strong>")));

		mvc.perform(get("/manage-internships").session(admin()).param("keyword", "paging intern").param("page", "1"))
				.andExpect(model().attribute("internships", org.hamcrest.Matchers.hasSize(3)));

		mvc.perform(get("/manage-internships").session(admin()).param("keyword", "paging intern")
				.param("location", "pune")).andExpect(content().string(containsString("of <strong>12</strong>")));

		// asking for a page past the end goes to the last real page
		mvc.perform(get("/manage-internships").session(admin()).param("keyword", "paging intern").param("page", "9"))
				.andExpect(redirectedUrl("/manage-internships?keyword=paging%20intern&page=1"));
	}

	@Test
	void applicantsCanBeFilteredByNameAndStatus() throws Exception {
		Internships i = newInternship("Filter Intern", "Remote");
		InternshipApplication a1 = apply(newStudent("asha.f@demo.test", "Asha Filter"), i);
		apply(newStudent("bilal.f@demo.test", "Bilal Filter"), i);
		a1.setStatus(ApplicationStatus.ACCEPTED);
		applicationRepo.save(a1);

		mvc.perform(get("/admin-applicants").session(admin()).param("id", i.getId().toString()))
				.andExpect(model().attribute("applications", org.hamcrest.Matchers.hasSize(2)));
		mvc.perform(get("/admin-applicants").session(admin()).param("id", i.getId().toString()).param("q", "bilal"))
				.andExpect(model().attribute("applications", org.hamcrest.Matchers.hasSize(1)));
		mvc.perform(get("/admin-applicants").session(admin()).param("id", i.getId().toString())
				.param("status", "ACCEPTED"))
				.andExpect(model().attribute("applications", org.hamcrest.Matchers.hasSize(1)));
		// an unknown status is ignored rather than causing an error
		mvc.perform(get("/admin-applicants").session(admin()).param("id", i.getId().toString())
				.param("status", "NOPE")).andExpect(status().isOk())
				.andExpect(model().attribute("applications", org.hamcrest.Matchers.hasSize(2)));
	}

	@Test
	void acceptingAnApplicationNotifiesTheStudent() throws Exception {
		Student s = newStudent("notify.me@demo.test", "Notify Me");
		Student other = newStudent("not.me@demo.test", "Not Me");
		Internships i = newInternship("Notify Intern", "Remote");
		InternshipApplication app = apply(s, i);

		mvc.perform(post("/admin/application/update").session(admin()).param("appId", app.getId().toString())
				.param("action", "accept").param("internshipId", i.getId().toString()));

		List<StudentNotification> mine = notificationRepo
				.findByStudentId(s.getStudid(), org.springframework.data.domain.Pageable.unpaged()).getContent();
		assertThat(mine).hasSize(1);
		StudentNotification n = mine.get(0);
		assertThat(n.getTitle()).isEqualTo("Application accepted");
		assertThat(n.getMessage()).contains("Notify Intern");
		assertThat(n.isUnread()).isTrue();

		mvc.perform(get("/student-notifications").session(student(s))).andExpect(status().isOk())
				.andExpect(model().attribute("unreadAlerts", 1L))
				.andExpect(content().string(containsString("Application accepted")));

		// another student cannot open (or mark read) someone else's notification
		mvc.perform(post("/student-notifications/" + n.getId() + "/open").session(student(other)))
				.andExpect(redirectedUrl("/student-notifications"));
		assertThat(notificationRepo.findById(n.getId()).orElseThrow().isUnread()).isTrue();

		mvc.perform(post("/student-notifications/" + n.getId() + "/open").session(student(s)))
				.andExpect(redirectedUrl("/student-internship-detail?id=" + i.getId()));
		assertThat(notificationRepo.findById(n.getId()).orElseThrow().isUnread()).isFalse();

		// the list is student-only
		mvc.perform(get("/student-notifications")).andExpect(status().is3xxRedirection());
	}

	@Test
	void markAllReadClearsTheBadge() throws Exception {
		Student s = newStudent("read.all@demo.test", "Read All");
		notificationRepo.save(new StudentNotification(s.getStudid(), "One", "First", "/student-dashboard"));
		notificationRepo.save(new StudentNotification(s.getStudid(), "Two", "Second", null));
		assertThat(notificationRepo.countByStudentIdAndReadAtIsNull(s.getStudid())).isEqualTo(2);

		mvc.perform(post("/student-notifications/read-all").session(student(s)))
				.andExpect(redirectedUrl("/student-notifications"));
		assertThat(notificationRepo.countByStudentIdAndReadAtIsNull(s.getStudid())).isZero();
	}

	@Test
	void notificationLinksStayOnThisSite() {
		assertThat(com.example.demo.service.NotificationServiceAccess.safeLink("/student-internships"))
				.isEqualTo("/student-internships");
		assertThat(com.example.demo.service.NotificationServiceAccess.safeLink("//evil.example/x")).isNull();
		assertThat(com.example.demo.service.NotificationServiceAccess.safeLink("https://evil.example")).isNull();
		assertThat(com.example.demo.service.NotificationServiceAccess.safeLink("/a\\b")).isNull();
		assertThat(com.example.demo.service.NotificationServiceAccess.safeLink(null)).isNull();
	}
}
