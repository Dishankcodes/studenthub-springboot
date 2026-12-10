package com.example.demo.controller;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.service.EmailService;
import com.example.demo.service.FileStorageService;
import com.example.demo.entity.CertificateTemplate;
import com.example.demo.entity.InternshipApplication;
import com.example.demo.entity.InternshipCertificate;
import com.example.demo.entity.Internships;
import com.example.demo.entity.Student;
import com.example.demo.enums.ApplicationStatus;
import com.example.demo.enums.CertificateType;
import com.example.demo.repository.ApplicationRepository;
import com.example.demo.repository.CertificateTemplateRepository;
import com.example.demo.repository.InternshipCertificateRepository;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfWriter;

@Controller
public class AdminSelectionController {

	private static final Logger log = LoggerFactory.getLogger(AdminSelectionController.class);

	@Autowired
	private com.example.demo.service.NotificationService notificationService;

	@Autowired
	private ApplicationRepository applicationRepo;

	@Autowired
	private InternshipCertificateRepository internshipCertRepo;

	@Autowired
	private CertificateTemplateRepository templateRepo;

	@Autowired
	private EmailService emailService;

	@Autowired
	private FileStorageService storage;

	@GetMapping("/admin-final-selection")
	public String finalSelection(@RequestParam Integer internshipId, Model model) {

		List<InternshipApplication> applications = applicationRepo.findByInternship_IdAndStatusIn(internshipId,
				List.of(ApplicationStatus.PASSED, ApplicationStatus.SELECTED, ApplicationStatus.COMPLETED));

		model.addAttribute("applications", applications);
		model.addAttribute("templates", templateRepo.findByType(CertificateType.INTERNSHIP));
		model.addAttribute("internshipId", internshipId);

		return "admin-final-selection";
	}

	@PostMapping("/admin/select-student")
	public String selectStudent(@RequestParam Integer studentId, @RequestParam Integer internshipId) {

		InternshipApplication app = applicationRepo.findByStudent_StudidAndInternship_Id(studentId, internshipId)
				.orElse(null);

		if (app != null) {
			// save the status change first, then notify (mail failures must not lose the update)
			app.setStatus(ApplicationStatus.SELECTED);
			applicationRepo.save(app);
			notificationService.applicationStatusChanged(app);

			Internships i = app.getInternship();
			try {
				emailService.sendOfferLetter(app.getEmail(), app.getFullName(), i.getTitle(), i.getRole(),
						i.getType(), i.getLocation(), i.getStipend(), i.getDuration(), i.getStartDate());
			} catch (RuntimeException e) {
				log.warn("Offer letter mail failed for application {}: {}", app.getId(), e.getMessage());
			}
		}

		return "redirect:/admin-final-selection?internshipId=" + internshipId;
	}

	@PostMapping("/admin/give-badge")
	public String giveBadge(@RequestParam Integer appId, @RequestParam String badgeTitle, RedirectAttributes ra) {

		InternshipApplication app = applicationRepo.findById(appId).orElse(null);

		if (app == null) {
			ra.addFlashAttribute("error", "Application not found");
			return "redirect:/manage-internships";
		}

		app.setBadgeGiven(true);
		app.setBadgeTitle(badgeTitle);
		applicationRepo.save(app);
		notificationService.notify(app.getStudent() != null ? app.getStudent().getStudid() : null, "Badge awarded",
				"You earned the badge \"" + badgeTitle + "\" for " + app.getInternship().getTitle() + ".",
				"/student-profile");

		ra.addFlashAttribute("msg", "🏆 Badge '" + badgeTitle + "' awarded to " + app.getFullName());

		return "redirect:/admin-final-selection?internshipId=" + app.getInternship().getId();
	}

	/** Loads an image referenced by a public "/uploads/..." URL, or null if it is missing on disk. */
	private Image loadUploadedImage(String publicUrl) throws Exception {
		Path p = storage.toPath(publicUrl);
		if (p == null || !Files.isRegularFile(p)) {
			return null;
		}
		return Image.getInstance(p.toString());
	}

	private String generateInternshipPdf(Student student, Internships internship, CertificateTemplate template)
			throws Exception {

		// NOTE: keep the "certificates/student-{id}/..." layout - access control relies on it
		String subDir = "certificates/student-" + student.getStudid() + "/internship-" + internship.getId();
		Path pdfPath = storage.dir(subDir).resolve("internship-certificate.pdf");

		com.lowagie.text.Rectangle pageSize = PageSize.A4.rotate();
		Document document = new Document(pageSize);

		try (OutputStream out = Files.newOutputStream(pdfPath)) {
			PdfWriter writer = PdfWriter.getInstance(document, out);
			document.open();
			try {
				Image bg = loadUploadedImage(template.getBackgroundImage());
				if (bg != null) {
					bg.scaleAbsolute(pageSize.getWidth(), pageSize.getHeight());
					bg.setAbsolutePosition(0, 0);
					writer.getDirectContentUnder().addImage(bg);
				}

				PdfContentByte text = writer.getDirectContent();

				BaseFont bold = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.WINANSI, BaseFont.EMBEDDED);
				BaseFont normal = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.EMBEDDED);

				float centerX = pageSize.getWidth() / 2;
				float centerY = pageSize.getHeight() / 2;

				String fullName = student.getFullname() != null ? student.getFullname().toUpperCase() : "";

				text.beginText();
				text.setFontAndSize(bold, 34);
				text.showTextAligned(Element.ALIGN_CENTER, fullName, centerX, centerY + 20, 0);
				text.endText();

				text.beginText();
				text.setFontAndSize(normal, 16);
				text.showTextAligned(Element.ALIGN_CENTER,
						"has successfully completed the Internship Program as " + internship.getRole(), centerX,
						centerY - 40, 0);
				text.endText();

				text.beginText();
				text.setFontAndSize(normal, 12);
				text.showTextAligned(Element.ALIGN_LEFT, "Issued on: " + LocalDate.now(),
						pageSize.getWidth() - 150, 100, 0);
				text.endText();

				Image sign = loadUploadedImage(template.getSignatureImage());
				if (sign != null) {
					sign.scaleToFit(150, 80);
					sign.setAbsolutePosition(pageSize.getWidth() - 200, 120);
					document.add(sign);
				}
			} finally {
				if (document.isOpen()) {
					document.close();
				}
			}
		}

		return "/uploads/" + subDir + "/internship-certificate.pdf";
	}

	@PostMapping("/admin/give-certificate")
	@Transactional
	public String giveCertificate(@RequestParam Integer appId, @RequestParam Integer templateId,
			RedirectAttributes ra) throws Exception {

		InternshipApplication app = applicationRepo.findById(appId).orElse(null);

		if (app == null) {
			ra.addFlashAttribute("error", "Application not found");
			return "redirect:/manage-internships";
		}

		Integer internshipId = app.getInternship().getId();

		CertificateTemplate template = templateRepo.findById(templateId).orElse(null);

		if (template == null) {
			ra.addFlashAttribute("error", "Template not found");
			return "redirect:/admin-final-selection?internshipId=" + internshipId;
		}

		InternshipCertificate cert = new InternshipCertificate();
		cert.setStudent(app.getStudent());
		cert.setInternship(app.getInternship());
		cert.setTemplate(template);
		cert.setIssuedAt(LocalDate.now());
		cert.setCertificateNumber(com.example.demo.util.CertificateNumber.generate("INT"));
		cert.setPdfPath(generateInternshipPdf(app.getStudent(), app.getInternship(), template));

		internshipCertRepo.save(cert);

		app.setCertificateGenerated(true);
		app.setCertificateTemplateId(templateId);
		app.setStatus(ApplicationStatus.COMPLETED);

		applicationRepo.save(app);
		notificationService.applicationStatusChanged(app);

		ra.addFlashAttribute("msg", "🎓 Internship completed & certificate generated for " + app.getFullName());

		return "redirect:/admin-final-selection?internshipId=" + internshipId;
	}
}
