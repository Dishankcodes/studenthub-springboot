package com.example.demo;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.example.demo.entity.Admin;
import com.example.demo.entity.ChatMessage;
import com.example.demo.entity.ChatRoom;
import com.example.demo.entity.ChatUser;
import com.example.demo.entity.Connection;
import com.example.demo.entity.Course;
import com.example.demo.entity.CourseFeedback;
import com.example.demo.entity.CourseModule;
import com.example.demo.entity.Enrollment;
import com.example.demo.entity.Lesson;
import com.example.demo.entity.Student;
import com.example.demo.entity.Teacher;
import com.example.demo.enums.ConnectionStatus;
import com.example.demo.enums.CourseLevel;
import com.example.demo.enums.CourseStatus;
import com.example.demo.enums.CourseType;
import com.example.demo.enums.LessonType;
import com.example.demo.enums.UserType;
import com.example.demo.repository.AdminRepository;
import com.example.demo.repository.ChatMessageRepository;
import com.example.demo.repository.ChatRoomRepository;
import com.example.demo.repository.ChatUserRepository;
import com.example.demo.repository.ConnectionRepository;
import com.example.demo.repository.CourseFeedbackRepository;
import com.example.demo.repository.CourseModuleRepository;
import com.example.demo.repository.CourseRepository;
import com.example.demo.repository.EnrollmentRepository;
import com.example.demo.repository.LessonRepository;
import com.example.demo.repository.StudentRepository;
import com.example.demo.repository.TeacherRepository;

import jakarta.persistence.EntityManagerFactory;

/**
 * Counts SQL statements per page on a realistic data set. Every statement is a
 * round trip to the (remote) database, so this number is what makes pages slow.
 * Fails if a page goes over its budget, so N+1 query regressions are caught.
 */
@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:perf;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER,VALUE",
		"spring.jpa.properties.hibernate.generate_statistics=true",
		"logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=WARN" })
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class QueryCountTests {

	/** Maximum statements allowed per page with the seeded data below. */
	private static final int BUDGET = 60;

	@Autowired MockMvc mvc;
	@Autowired EntityManagerFactory emf;
	@Autowired AdminRepository adminRepo;
	@Autowired TeacherRepository teacherRepo;
	@Autowired StudentRepository studentRepo;
	@Autowired CourseRepository courseRepo;
	@Autowired CourseModuleRepository moduleRepo;
	@Autowired LessonRepository lessonRepo;
	@Autowired EnrollmentRepository enrollmentRepo;
	@Autowired CourseFeedbackRepository feedbackRepo;
	@Autowired ChatUserRepository chatUserRepo;
	@Autowired ChatRoomRepository roomRepo;
	@Autowired ChatMessageRepository messageRepo;
	@Autowired ConnectionRepository connectionRepo;

	MockHttpSession admin = new MockHttpSession();
	MockHttpSession teacher = new MockHttpSession();
	MockHttpSession student = new MockHttpSession();
	Integer firstCourseId;

	@BeforeAll
	void seed() {
		Admin a = new Admin();
		a.setEmail("perf-admin@test.local");
		a.setUsername("admin");
		a.setPassword("x");
		adminRepo.save(a);
		admin.setAttribute("adminEmail", a.getEmail());
		admin.setAttribute("adminUsername", "admin");

		Teacher t = new Teacher();
		t.setEmail("perf-teacher@test.local");
		t.setFirstname("Tara");
		t.setLastname("T");
		t.setPhoneno("8888888888");
		t = teacherRepo.save(t);
		teacher.setAttribute("teacherId", t.getTeacherId());
		ChatUser tChat = chatUser(t.getTeacherId(), UserType.TEACHER);

		List<Course> courses = new ArrayList<>();
		for (int c = 0; c < 12; c++) {
			Course course = new Course();
			course.setTitle("Course " + c);
			course.setDescription("Description " + c);
			course.setPrice(c % 2 == 0 ? 0.0 : 499.0);
			course.setType(c % 2 == 0 ? CourseType.free : CourseType.paid);
			course.setLevel(CourseLevel.BEGINNER);
			course.setStatus(CourseStatus.PUBLISHED);
			course.setTeacher(t);
			course = courseRepo.save(course);
			courses.add(course);
			for (int m = 0; m < 3; m++) {
				CourseModule mod = new CourseModule();
				mod.setTitle("Module " + m);
				mod.setPosition(m);
				mod.setCourse(course);
				mod = moduleRepo.save(mod);
				for (int l = 0; l < 3; l++) {
					Lesson lesson = new Lesson();
					lesson.setTitle("Lesson " + l);
					lesson.setType(LessonType.VIDEO);
					lesson.setPosition(l);
					lesson.setModule(mod);
					lessonRepo.save(lesson);
				}
			}
		}
		firstCourseId = courses.get(0).getCourseId();

		Student me = student("perf-me@test.local");
		student.setAttribute("studentId", me.getStudid());
		student.setAttribute("studentEmail", me.getEmail());
		ChatUser meChat = chatUser(me.getStudid(), UserType.STUDENT);
		for (Course course : courses) {
			enroll(me, course);
		}
		room(meChat, tChat, courses.get(0));

		for (int s = 0; s < 30; s++) {
			Student other = student("perf-s" + s + "@test.local");
			ChatUser otherChat = chatUser(other.getStudid(), UserType.STUDENT);
			for (int k = 0; k < 3; k++) {
				Course course = courses.get((s + k) % courses.size());
				enroll(other, course);
				CourseFeedback f = new CourseFeedback();
				f.setCourse(course);
				f.setStudent(other);
				f.setRating(1 + (s + k) % 5);
				f.setComment("ok");
				feedbackRepo.save(f);
			}
			if (s < 15) {
				Connection con = new Connection();
				con.setSender(meChat);
				con.setReceiver(otherChat);
				con.setStatus(ConnectionStatus.ACCEPTED);
				connectionRepo.save(con);
				room(meChat, otherChat, null);
			}
		}
	}

	@Test
	void pagesStayWithinQueryBudget() throws Exception {
		Map<String, MockHttpSession> pages = new LinkedHashMap<>();
		pages.put("/", null);
		pages.put("/courses", null);
		pages.put("/student-dashboard", student);
		pages.put("/student-course", student);
		pages.put("/student-learning", student);
		pages.put("/student-feedback", student);
		pages.put("/student-chat", student);
		pages.put("/student-search", student);
		pages.put("/student-course-details?courseId=" + firstCourseId, student);
		pages.put("/student-course-player/" + firstCourseId, student);
		pages.put("/teacher-dashboard", teacher);
		pages.put("/teacher-course", teacher);
		pages.put("/teacher-students", teacher);
		pages.put("/teacher-chat", teacher);
		pages.put("/admin-dashboard", admin);
		pages.put("/manage-courses", admin);
		pages.put("/manage-students", admin);
		pages.put("/admin-chat", admin);

		Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
		List<String> overBudget = new ArrayList<>();
		StringBuilder report = new StringBuilder("\n===== SQL statements per page =====\n");
		for (var e : pages.entrySet()) {
			stats.clear();
			System.out.println("### PAGE " + e.getKey());
			var req = get(e.getKey());
			if (e.getValue() != null) {
				req.session(e.getValue());
			}
			int status = mvc.perform(req).andReturn().getResponse().getStatus();
			long n = stats.getPrepareStatementCount();
			report.append(String.format("%-45s %4d queries  (HTTP %d)%n", e.getKey(), n, status));
			if (n > BUDGET) {
				overBudget.add(e.getKey() + " = " + n);
			}
		}
		System.out.println(report);
		org.assertj.core.api.Assertions.assertThat(overBudget).as("pages over " + BUDGET + " queries").isEmpty();
	}

	private Student student(String email) {
		Student s = new Student();
		s.setEmail(email);
		s.setFullname(email.substring(0, email.indexOf('@')));
		s.setPassword("x");
		return studentRepo.save(s);
	}

	private ChatUser chatUser(Integer refId, UserType type) {
		ChatUser u = new ChatUser();
		u.setRefId(refId);
		u.setType(type);
		return chatUserRepo.save(u);
	}

	private void enroll(Student s, Course c) {
		Enrollment e = new Enrollment();
		e.setStudent(s);
		e.setCourse(c);
		enrollmentRepo.save(e);
	}

	private void room(ChatUser a, ChatUser b, Course course) {
		ChatRoom r = new ChatRoom();
		r.setUser1(a);
		r.setUser2(b);
		r.setCourse(course);
		r = roomRepo.save(r);
		for (int i = 0; i < 3; i++) {
			ChatMessage m = new ChatMessage();
			m.setChatRoom(r);
			m.setSender(i % 2 == 0 ? b : a);
			m.setContent("hello " + i);
			messageRepo.save(m);
		}
	}
}
