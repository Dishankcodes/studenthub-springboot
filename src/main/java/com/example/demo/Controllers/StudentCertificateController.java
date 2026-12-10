package com.example.demo.Controllers;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.example.demo.Service.FileStorageService;
import com.example.demo.entity.CertificateTemplate;
import com.example.demo.entity.Course;
import com.example.demo.entity.CourseCertificate;
import com.example.demo.entity.Student;
import com.example.demo.enums.CertificateType;
import com.example.demo.repository.CertificateTemplateRepository;
import com.example.demo.repository.CourseCertificateRepository;
import com.example.demo.repository.CourseRepository;
import com.example.demo.repository.EnrollmentRepository;
import com.example.demo.repository.LessonProgressRepository;
import com.example.demo.repository.StudentRepository;
import com.example.demo.util.CertificateNumber;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfWriter;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@Controller
public class StudentCertificateController {

	@Autowired
	private CourseRepository courseRepo;
	@Autowired
	private LessonProgressRepository lessonProgressRepo;
	@Autowired
	private CourseCertificateRepository certificateRepo;
	@Autowired
	private CertificateTemplateRepository templateRepo;
	@Autowired
	private StudentRepository studentRepo;
	@Autowired
	private EnrollmentRepository enrollmentRepo;
	@Autowired
	private FileStorageService storage;

	@Transactional // may save the certificate record; also lets the course structure load
	@GetMapping("/student/certificate/{courseId}")
	public String generateCertificate(@PathVariable Integer courseId, HttpSession session) throws Exception {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null) {
			return "redirect:/student-login";
		}

		Student student = studentRepo.findById(studentId).orElse(null);
		if (student == null) {
			return "redirect:/student-login";
		}

		Course course = courseRepo.findById(courseId).orElse(null);
		if (course == null || !enrollmentRepo.existsByStudentStudidAndCourseCourseId(studentId, courseId)) {
			return "redirect:/student-learning";
		}

		/* 1. Completion check */
		long completed = lessonProgressRepo.countByStudentStudidAndLessonModuleCourseCourseIdAndCompletedTrue(studentId,
				courseId);

		long total = course.getModules().stream().mapToLong(m -> m.getLessons().size()).sum();

		if (total == 0 || completed < total) {
			return "redirect:/student-course-player/" + courseId;
		}

		/* 2. Already generated? -> download */
		CourseCertificate existing = certificateRepo.findByStudentStudidAndCourseCourseId(studentId, courseId)
				.orElse(null);

		if (existing != null) {
			return "redirect:/student/certificate/download/" + existing.getId();
		}

		/* 3. Active template */
		CertificateTemplate template = templateRepo.findAll().stream()
				.filter(t -> t.isActive() && t.getType() == CertificateType.COURSE).findFirst().orElse(null);

		if (template == null) {
			return "redirect:/student-course-player/" + courseId + "?certError=true";
		}

		/* 4. Generate PDF */
		// Random, unguessable number: the /verify/{certNumber} page is public, so a
		// predictable (timestamp-based) number would let anyone enumerate certificates
		// and harvest the student names and courses shown there.
		String certNumber = CertificateNumber.generate("CERT");
		String pdfPath = generatePdf(student, course, template, certNumber);

		/* 5. Save record */
		CourseCertificate cert = new CourseCertificate();
		cert.setStudent(student);
		cert.setCourse(course);
		cert.setTemplate(template);
		cert.setIssuedAt(LocalDate.now());
		cert.setCertificateNumber(certNumber);
		cert.setPdfPath(pdfPath);
		certificateRepo.save(cert);

		return "redirect:/student/certificate/download/" + cert.getId();
	}

	@GetMapping("/student/certificate/download/{id}")
	public void downloadCertificate(@PathVariable Integer id, HttpSession session, HttpServletResponse response)
			throws IOException {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null) {
			response.sendRedirect("/student-login");
			return;
		}

		CourseCertificate cert = certificateRepo.findById(id).orElse(null);

		if (cert == null || cert.getStudent() == null || !studentId.equals(cert.getStudent().getStudid())) {
			response.sendError(HttpServletResponse.SC_NOT_FOUND);
			return;
		}

		Path file = storage.toPath(cert.getPdfPath());
		if (file == null || !Files.isRegularFile(file)) {
			response.sendError(HttpServletResponse.SC_NOT_FOUND, "Certificate file not found");
			return;
		}

		String title = cert.getCourse() != null && cert.getCourse().getTitle() != null ? cert.getCourse().getTitle()
				: "Course";
		String safeCourseName = title.replaceAll("[^a-zA-Z0-9 ]", "").trim().replace(" ", "_");

		String fileName = "EduPlatform-" + safeCourseName + "-Certificate.pdf";

		response.setContentType("application/pdf");
		response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");

		Files.copy(file, response.getOutputStream());
		response.getOutputStream().flush();
	}

	/** Loads an image referenced by a public "/uploads/..." URL, or null if it is missing / invalid. */
	private Image loadImage(String url) {
		Path p = storage.toPath(url);
		if (p == null || !Files.isRegularFile(p)) {
			return null;
		}
		try {
			return Image.getInstance(p.toString());
		} catch (Exception e) {
			return null;
		}
	}

	private String generatePdf(Student student, Course course, CertificateTemplate template, String certNumber)
			throws Exception {

		String subDir = "certificates/student-" + student.getStudid() + "/course-" + course.getCourseId();
		Path dir = storage.dir(subDir);
		Path pdfFile = dir.resolve("certificate.pdf");

		com.lowagie.text.Rectangle pageSize = PageSize.A4.rotate();

		try (OutputStream out = Files.newOutputStream(pdfFile)) {

			Document document = new Document(pageSize);
			try {
				PdfWriter writer = PdfWriter.getInstance(document, out);

				document.open();

				Image bg = loadImage(template.getBackgroundImage());
				if (bg != null) {
					bg.scaleAbsolute(pageSize.getWidth(), pageSize.getHeight());
					bg.setAbsolutePosition(0, 0);
					writer.getDirectContentUnder().addImage(bg);
				}

				PdfContentByte text = writer.getDirectContent();
				BaseFont bold = BaseFont.createFont(BaseFont.TIMES_BOLD, BaseFont.WINANSI, BaseFont.EMBEDDED);
				BaseFont normal = BaseFont.createFont(BaseFont.TIMES_ROMAN, BaseFont.WINANSI, BaseFont.EMBEDDED);

				float centerX = pageSize.getWidth() / 2;
				float centerY = pageSize.getHeight() / 2;

				String name = student.getFullname() != null ? student.getFullname().toUpperCase() : "";
				String title = course.getTitle() != null ? course.getTitle() : "";

				text.beginText();
				text.setFontAndSize(bold, 46);
				text.showTextAligned(Element.ALIGN_CENTER, name, centerX, centerY + 60, 0);
				text.endText();

				text.beginText();
				text.setFontAndSize(normal, 18);
				text.showTextAligned(Element.ALIGN_CENTER, "has successfully completed the course", centerX,
						centerY + 10, 0);
				text.endText();

				text.beginText();
				text.setFontAndSize(bold, 24);
				text.showTextAligned(Element.ALIGN_CENTER, title, centerX, centerY - 25, 0);
				text.endText();

				float rightX = pageSize.getWidth() - 60;
				float baseY = 100;

				Image sign = loadImage(template.getSignatureImage());
				if (sign != null) {
					sign.scaleToFit(140, 70);
					sign.setAbsolutePosition(rightX - 140, baseY + 50);
					document.add(sign);
				}

				text.beginText();
				text.setFontAndSize(normal, 12);
				text.showTextAligned(Element.ALIGN_RIGHT, "Issued on: " + LocalDate.now(), rightX, baseY, 0);
				text.endText();

				text.beginText();
				text.setFontAndSize(normal, 12);
				text.showTextAligned(Element.ALIGN_RIGHT, "Certificate No: " + certNumber, rightX, baseY - 18, 0);
				text.endText();

				text.beginText();
				text.setFontAndSize(normal, 10);
				text.showTextAligned(Element.ALIGN_RIGHT, "verify/" + certNumber, rightX, baseY - 35, 0);
				text.endText();
			} finally {
				if (document.isOpen()) {
					document.close();
				}
			}
		}

		return "/uploads/" + subDir + "/certificate.pdf";
	}

}
