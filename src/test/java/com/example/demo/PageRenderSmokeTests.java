package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.example.demo.Service.PasswordService;
import com.example.demo.entity.Admin;
import com.example.demo.entity.Student;
import com.example.demo.entity.Teacher;
import com.example.demo.repository.AdminRepository;
import com.example.demo.repository.StudentRepository;
import com.example.demo.repository.TeacherRepository;

/**
 * Opens every main page as the right role (with an almost-empty database) and
 * fails if any of them crashes with a 5xx — catches broken Thymeleaf templates,
 * missing views and null-pointer bugs in controllers.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PageRenderSmokeTests {

	@Autowired
	MockMvc mvc;
	@Autowired
	AdminRepository adminRepo;
	@Autowired
	TeacherRepository teacherRepo;
	@Autowired
	StudentRepository studentRepo;
	@Autowired
	PasswordService passwords;

	MockHttpSession admin;
	MockHttpSession teacher;
	MockHttpSession student;

	@BeforeEach
	void seed() {
		Admin a = adminRepo.findByEmail("admin@test.local").orElseGet(() -> {
			Admin x = new Admin();
			x.setEmail("admin@test.local");
			x.setUsername("admin");
			x.setPassword(passwords.hash("pw"));
			return adminRepo.save(x);
		});
		admin = new MockHttpSession();
		admin.setAttribute("adminEmail", a.getEmail());
		admin.setAttribute("adminUsername", a.getUsername());

		Teacher t = teacherRepo.findByemail("teacher@test.local");
		if (t == null) {
			t = new Teacher();
			t.setEmail("teacher@test.local");
			t.setFirstname("Tara");
			t.setLastname("Teacher");
			t.setPhoneno("9999999999");
			t = teacherRepo.save(t);
		}
		teacher = new MockHttpSession();
		teacher.setAttribute("teacherId", t.getTeacherId());

		Student s = studentRepo.findByEmail("student@test.local").orElseGet(() -> {
			Student x = new Student();
			x.setEmail("student@test.local");
			x.setFullname("Sam Student");
			x.setPassword(passwords.hash("pw"));
			return studentRepo.save(x);
		});
		student = new MockHttpSession();
		student.setAttribute("studentId", s.getStudid());
		student.setAttribute("studentEmail", s.getEmail());
	}

	@Test
	void publicPagesRender() throws Exception {
		check(null, "/", "/courses", "/about", "/blog", "/career", "/student-login", "/admin-login", "/teacher-auth",
				"/teacher-register", "/student-privacy", "/teacher-homepage", "/teacher_about", "/teacher-privacy",
				"/admin-homepage", "/admin_about", "/verify/NOPE-123");
	}

	@Test
	void adminPagesRender() throws Exception {
		check(admin, "/admin-dashboard", "/manage-students", "/manage-teachers", "/admin-feedback", "/admin-settings",
				"/admin-design", "/manage-internships", "/admin-post-internships", "/admin-applicants",
				"/admin-internship-test", "/admin-final-selection", "/manage-courses", "/admin-note-categories",
				"/admin-announcement", "/admin-chat", "/admin-course/view/12345", "/admin-instructor-view/12345",
				"/admin-student-dashboard?id=12345", "/admin-test-results?internshipId=12345",
				"/admin-evaluate-test?attemptId=12345");
	}

	@Test
	void teacherPagesRender() throws Exception {
		check(teacher, "/teacher-dashboard", "/teacher-course", "/teacher-creates-course", "/teacher-students",
				"/teacher-feedback", "/teacher-profile", "/teacher-activity", "/teacher-chat",
				"/teacher-course/analytics/12345", "/teacher-creates-course?courseId=12345");
	}

	@Test
	void studentPagesRender() throws Exception {
		check(student, "/student-dashboard", "/student-learning", "/student-stuff", "/student-feedback",
				"/student-course", "/student-internships", "/student-profile", "/student-search",
				"/student-notification", "/student-chat", "/student-course-details?courseId=12345",
				"/student-course-player/12345", "/student-internship-detail?id=12345",
				"/student-view-profile?id=12345", "/student-teacher-view?id=12345", "/student/next-step");
	}

	private void check(MockHttpSession session, String... urls) throws Exception {
		List<String> failures = new ArrayList<>();
		for (String url : urls) {
			try {
				var req = get(url);
				if (session != null) {
					req.session(session);
				}
				MvcResult r = mvc.perform(req).andReturn();
				int code = r.getResponse().getStatus();
				if (code >= 500) {
					failures.add(url + " -> " + code + " " + (r.getResolvedException() == null ? ""
							: r.getResolvedException().toString()));
				}
			} catch (Exception e) {
				Throwable root = e;
				while (root.getCause() != null) {
					root = root.getCause();
				}
				failures.add(url + " -> " + root.getClass().getSimpleName() + ": " + root.getMessage());
			}
		}
		assertThat(failures).as("pages that crashed").isEmpty();
	}
}
