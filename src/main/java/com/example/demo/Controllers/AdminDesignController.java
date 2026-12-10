package com.example.demo.Controllers;

import java.io.IOException;
import java.time.LocalDate;

import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.Service.FileStorageService;
import com.example.demo.entity.CertificateTemplate;
import com.example.demo.enums.CertificateType;
import com.example.demo.repository.CertificateTemplateRepository;

@Controller
public class AdminDesignController {

	private final CertificateTemplateRepository templateRepo;
	private final FileStorageService storage;

	AdminDesignController(CertificateTemplateRepository templateRepo, FileStorageService storage) {
		this.templateRepo = templateRepo;
		this.storage = storage;
	}

	@GetMapping("/admin-design")
	public String designTemplate(Model model) {

		model.addAttribute("courseTemplates", templateRepo.findByType(CertificateType.COURSE));

		model.addAttribute("internshipTemplates", templateRepo.findByType(CertificateType.INTERNSHIP));
		return "admin-design";
	}

	@PostMapping("/certificate-template/save")
	public String saveTemplate(@RequestParam String name, @RequestParam MultipartFile backgroundImage,
			@RequestParam(required = false) MultipartFile signatureImage, @RequestParam String fontFamily,
			@RequestParam String fontColor, @RequestParam CertificateType type, RedirectAttributes ra)
			throws IOException {

		CertificateTemplate template = new CertificateTemplate();
		template.setName(name);
		template.setType(type);

		String backgroundUrl = null;
		try {
			backgroundUrl = storage.store(backgroundImage, "certificate-templates", FileStorageService.Kind.IMAGE);
			template.setBackgroundImage(backgroundUrl);

			if (signatureImage != null && !signatureImage.isEmpty()) {
				template.setSignatureImage(storage.store(signatureImage, "cert-sign", FileStorageService.Kind.IMAGE));
			}
		} catch (IllegalArgumentException e) {
			storage.deleteQuietly(backgroundUrl);
			ra.addFlashAttribute("error", e.getMessage());
			return "redirect:/admin-design";
		}

		template.setFontFamily(fontFamily);
		template.setFontColor(fontColor);
		template.setCreatedAt(LocalDate.now());
		template.setActive(false);

		templateRepo.save(template);
		return "redirect:/admin-design";
	}

	@PostMapping("/certificate-template/activate/{id}")
	@Transactional
	public String activateTemplate(@PathVariable Integer id) {

		CertificateTemplate selected = templateRepo.findById(id).orElse(null);
		if (selected == null) {
			return "redirect:/admin-design";
		}

		templateRepo.findByType(selected.getType()).forEach(t -> {
			t.setActive(false);
			templateRepo.save(t);
		});

		selected.setActive(true);
		templateRepo.save(selected);

		return "redirect:/admin-design";
	}
}
