package com.example.demo.Controllers;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.entity.ChatUser;
import com.example.demo.entity.Connection;
import com.example.demo.entity.InternshipApplication;
import com.example.demo.entity.Student;
import com.example.demo.Service.ChatDirectoryService;
import com.example.demo.Service.FileStorageService;
import com.example.demo.Service.PasswordService;
import com.example.demo.enums.ApplicationStatus;
import com.example.demo.enums.ConnectionStatus;
import com.example.demo.repository.ApplicationRepository;
import com.example.demo.repository.ChatUserRepository;
import com.example.demo.repository.ConnectionRepository;
import com.example.demo.repository.StudentRepository;

import jakarta.servlet.http.HttpSession;

@Controller
public class StudentProfileController {

	@Autowired
	private StudentRepository studentRepo;

	@Autowired
	private PasswordService passwordService;

	@Autowired
	private FileStorageService fileStorage;

	@Autowired
	private ApplicationRepository applicationRepo;
	
	@Autowired
	private ConnectionRepository connectionRepo;
	
	@Autowired
	private ChatUserRepository chatUserRepo;
	
	@Autowired
	private ChatDirectoryService chatDirectory;

	@GetMapping("/student-profile")
	public String studentProfile(HttpSession session, Model model, @RequestParam(required = false) Boolean edit) {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null)
			return "redirect:/student-login";

		Student student = studentRepo.findById(studentId).orElse(null);
		if (student == null) {
			session.invalidate();
			return "redirect:/student-login";
		}

		List<InternshipApplication> completedInternships = applicationRepo.findByStudent_Studid(studentId).stream()
				.filter(app -> app.getStatus() == ApplicationStatus.COMPLETED).toList();

		ChatUser me = chatUserRepo
		        .findByRefIdAndType(studentId, com.example.demo.enums.UserType.STUDENT)
		        .orElse(null);

		List<ChatUser> list = new ArrayList<>();

		if (me != null) {

		    List<Connection> connections =
		            connectionRepo.findBySenderIdAndStatusOrReceiverIdAndStatus(
		                    me.getId(), ConnectionStatus.ACCEPTED,
		                    me.getId(), ConnectionStatus.ACCEPTED
		            );

		    for (Connection c : connections) {

		        ChatUser other = c.getSender().getId().equals(me.getId())
		                ? c.getReceiver()
		                : c.getSender();

		        list.add(other);
		    }
		}
		
		ChatDirectoryService.Directory directory = chatDirectory.resolve(list);
		Map<Integer, String> nameMap = directory.nameMap();
		Map<Integer, String> imageMap = directory.imageMap();

		model.addAttribute("nameMap", nameMap);
		model.addAttribute("imageMap", imageMap);
		model.addAttribute("connections", list);
		model.addAttribute("completedInternships", completedInternships);
		model.addAttribute("student", student);
		model.addAttribute("editMode", edit != null && edit);

		return "student-profile";
	}

	@PostMapping("/student-profile/update")
	public String updateProfile(@RequestParam String fullname, @RequestParam String college,
			@RequestParam String degree, @RequestParam(required = false) List<String> interests, HttpSession session) {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null)
			return "redirect:/student-login";

		Student student = studentRepo.findById(studentId).orElse(null);
		if (student == null)
			return "redirect:/student-login";

		student.setFullname(fullname);
		student.setCollege(college);
		student.setDegree(degree);

		if (interests != null) {
			student.setInterests(String.join(", ", interests));
		}

		studentRepo.save(student);
		return "redirect:/student-profile";
	}

	@PostMapping("/student-profile/change-email")
	public String changeEmail(@RequestParam(required = false) String oldEmail,
			@RequestParam(required = false) String password, @RequestParam(required = false) String newEmail,
			HttpSession session, RedirectAttributes ra) {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null)
			return "redirect:/student-login";

		Student student = studentRepo.findById(studentId).orElse(null);
		if (student == null)
			return "redirect:/student-login";

		if (oldEmail == null || password == null || newEmail == null || newEmail.isBlank()) {
			ra.addFlashAttribute("emailError", "Please fill in all fields");
			return "redirect:/student-profile";
		}

		if (!student.getEmail().equalsIgnoreCase(oldEmail.trim())
				|| !passwordService.matches(password, student.getPassword())) {
			ra.addFlashAttribute("emailError", "Invalid credentials");
			return "redirect:/student-profile";
		}

		String cleanEmail = newEmail.trim();
		if (!cleanEmail.equalsIgnoreCase(student.getEmail()) && studentRepo.existsByEmail(cleanEmail)) {
			ra.addFlashAttribute("emailError", "This email is already in use");
			return "redirect:/student-profile";
		}

		student.setEmail(cleanEmail);
		studentRepo.save(student);
		ra.addFlashAttribute("profileSuccess", "Email updated successfully");

		return "redirect:/student-profile";
	}

	@PostMapping("/student-profile/change-password")
	public String changePassword(@RequestParam(required = false) String oldPassword,
			@RequestParam(required = false) String newPassword, @RequestParam(required = false) String confirmPassword,
			HttpSession session, RedirectAttributes ra) {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null)
			return "redirect:/student-login";

		Student student = studentRepo.findById(studentId).orElse(null);
		if (student == null)
			return "redirect:/student-login";

		if (oldPassword == null || !passwordService.matches(oldPassword, student.getPassword())) {
			ra.addFlashAttribute("passwordError", "Old password incorrect");
			return "redirect:/student-profile";
		}

		if (newPassword == null || newPassword.length() < 6) {
			ra.addFlashAttribute("passwordError", "New password must be at least 6 characters");
			return "redirect:/student-profile";
		}

		if (!newPassword.equals(confirmPassword)) {
			ra.addFlashAttribute("passwordError", "Passwords do not match");
			return "redirect:/student-profile";
		}

		student.setPassword(passwordService.hash(newPassword));
		studentRepo.save(student);
		ra.addFlashAttribute("profileSuccess", "Password updated successfully");

		return "redirect:/student-profile";
	}

	@PostMapping("/student-profile/upload-image")
	public String uploadProfileImage(@RequestParam(value = "image", required = false) MultipartFile file,
			HttpSession session, RedirectAttributes ra) {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null)
			return "redirect:/student-login";

		Student student = studentRepo.findById(studentId).orElse(null);
		if (student == null)
			return "redirect:/student-login";

		try {
			String oldImage = student.getProfileImage();
			String url = fileStorage.store(file, "profile", FileStorageService.Kind.IMAGE, "student_" + studentId);
			student.setProfileImage(url);
			studentRepo.save(student);
			if (oldImage != null && !oldImage.equals(url)) {
				fileStorage.deleteQuietly(oldImage);
			}
			ra.addFlashAttribute("profileSuccess", "Profile photo updated");
		} catch (IllegalArgumentException e) {
			ra.addFlashAttribute("profileError", e.getMessage());
		} catch (IOException e) {
			ra.addFlashAttribute("profileError", "Could not save the image. Please try again.");
		}

		return "redirect:/student-profile?edit=true";
	}

}
