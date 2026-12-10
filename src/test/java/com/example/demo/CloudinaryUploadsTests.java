package com.example.demo;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

/** With CLOUDINARY_URL set, "/uploads/..." links redirect to Cloudinary, after the usual access check. */
@SpringBootTest(properties = "app.storage.cloudinary-url=cloudinary://123456:test-secret@demo-cloud")
@AutoConfigureMockMvc
class CloudinaryUploadsTests {

	@Autowired
	MockMvc mvc;

	@Test
	void publicImagesRedirectToCloudinary() throws Exception {
		mvc.perform(get("/uploads/profile/student_1_1700_me.png")).andExpect(status().isFound())
				.andExpect(header().string("Location",
						startsWith("https://res.cloudinary.com/demo-cloud/image/upload/")));
	}

	@Test
	void privateFilesStillNeedALoginAndGetASignedUrl() throws Exception {
		mvc.perform(get("/uploads/resumes/7/1700_cv.pdf")).andExpect(status().isForbidden());

		MockHttpSession student = new MockHttpSession();
		student.setAttribute("studentId", 7);
		mvc.perform(get("/uploads/resumes/7/1700_cv.pdf").session(student)).andExpect(status().isFound())
				.andExpect(header().string("Location",
						startsWith("https://res.cloudinary.com/demo-cloud/raw/authenticated/s--")));

		// another student's certificate stays off limits
		mvc.perform(get("/uploads/certificates/student-8/course-1/certificate.pdf").session(student))
				.andExpect(status().isForbidden());
	}
}
