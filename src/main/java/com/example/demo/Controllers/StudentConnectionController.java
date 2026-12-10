package com.example.demo.Controllers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.example.demo.entity.ChatUser;
import com.example.demo.entity.Connection;
import com.example.demo.entity.Student;
import com.example.demo.entity.Teacher;
import com.example.demo.entity.TeacherProfile;
import com.example.demo.Service.ChatDirectoryService;
import com.example.demo.enums.ConnectionStatus;
import com.example.demo.enums.UserType;
import com.example.demo.repository.ChatUserRepository;
import com.example.demo.repository.ConnectionRepository;
import com.example.demo.repository.StudentRepository;
import com.example.demo.repository.TeacherProfileRepo;
import com.example.demo.repository.TeacherRepository;

import jakarta.servlet.http.HttpSession;

@Controller
public class StudentConnectionController {

	@Autowired
	private ChatUserRepository chatUserRepo;

	@Autowired
	private ConnectionRepository connectionRepo;

	@Autowired
	private StudentRepository studentRepo;

	@Autowired
	private TeacherRepository teacherRepo;

	@Autowired
	private TeacherProfileRepo teacherProfileRepo;

	@Autowired
	private ChatDirectoryService chatDirectory;

	// ================= 🔍 SEARCH =================
	@GetMapping("/student-search")
	public String searchUsers(@RequestParam(required = false) String keyword, HttpSession session, Model model) {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null)
			return "redirect:/student-login";

		ChatUser me = getOrCreate(studentId, UserType.STUDENT);

		List<Map<String, Object>> results = new ArrayList<>();

		List<Student> students;
		List<Teacher> teachers;

		if (keyword == null || keyword.trim().isEmpty()) {
			students = studentRepo.findAll(PageRequest.of(0, 5)).getContent();
			teachers = teacherRepo.findAll(PageRequest.of(0, 5)).getContent();
		}

		// 🔍 SEARCH MODE
		else {
			students = studentRepo.findByFullnameContainingIgnoreCase(keyword);
			teachers = teacherRepo.findByFirstnameContainingIgnoreCaseOrLastnameContainingIgnoreCase(keyword, keyword);
		}

		addStudentResults(results, students, studentId, me, true);
		addTeacherResults(results, teachers);

		model.addAttribute("results", results);

		return "student-search";
	}

	// ================= ➕ SEND REQUEST =================
	@PostMapping("/connection/send")
	public String sendRequest(@RequestParam Integer receiverId, HttpSession session) {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null)
			return "redirect:/student-login";

		ChatUser sender = getOrCreate(studentId, UserType.STUDENT);
		ChatUser receiver = chatUserRepo.findById(receiverId).orElse(null);

		if (receiver == null || receiver.getId().equals(sender.getId()))
			return "redirect:/student-search";

		// prevent duplicates in either direction
		if (!connectionRepo.findBetween(sender.getId(), receiver.getId()).isEmpty())
			return "redirect:/student-search";

		Connection c = new Connection();
		c.setSender(sender);
		c.setReceiver(receiver);
		c.setStatus(ConnectionStatus.PENDING);

		connectionRepo.save(c);

		return "redirect:/student-search";
	}

	// ================= 🔔 NOTIFICATIONS =================
	@GetMapping("/student-notification")
	public String notifications(HttpSession session, Model model) {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null)
			return "redirect:/student-login";

		ChatUser me = getOrCreate(studentId, UserType.STUDENT);

		// 🔹 Incoming requests
		List<Connection> received = connectionRepo.findByReceiverIdAndStatus(me.getId(), ConnectionStatus.PENDING);

		// 🔹 Sent requests
		List<Connection> sent = connectionRepo.findBySenderIdAndStatus(me.getId(), ConnectionStatus.PENDING);

		List<ChatUser> others = new ArrayList<>();
		for (Connection c : received)
			others.add(c.getSender());
		for (Connection c : sent)
			others.add(c.getReceiver());

		ChatDirectoryService.Directory directory = chatDirectory.resolve(others);
		Map<Integer, String> nameMap = directory.nameMap();
		Map<Integer, String> imageMap = directory.imageMap();

		model.addAttribute("nameMap", nameMap);
		model.addAttribute("imageMap", imageMap);
		model.addAttribute("receivedRequests", received);
		model.addAttribute("sentRequests", sent);

		return "student-notification";
	}

	/** Pending connection where the logged-in student is the sender (asSender) or receiver. */
	private Connection findOwnPending(Integer connectionId, HttpSession session, boolean asSender) {
		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null || connectionId == null)
			return null;

		ChatUser me = chatUserRepo.findByRefIdAndType(studentId, UserType.STUDENT).orElse(null);
		Connection c = connectionRepo.findById(connectionId).orElse(null);
		if (me == null || c == null || c.getStatus() != ConnectionStatus.PENDING)
			return null;

		ChatUser party = asSender ? c.getSender() : c.getReceiver();
		return party != null && me.getId().equals(party.getId()) ? c : null;
	}

	@PostMapping("/connection/cancel")
	public String cancel(@RequestParam(required = false) Integer id, HttpSession session) {

		Connection c = findOwnPending(id, session, true);
		if (c != null)
			connectionRepo.delete(c);

		return "redirect:/student-notification";
	}

	// ================= ✅ ACCEPT =================
	@PostMapping("/connection/accept")
	public String accept(@RequestParam(required = false) Integer id, HttpSession session) {

		Connection c = findOwnPending(id, session, false);
		if (c != null) {
			c.setStatus(ConnectionStatus.ACCEPTED);
			connectionRepo.save(c);
		}

		return "redirect:/student-notification";
	}

	// ================= ❌ REJECT =================
	@PostMapping("/connection/reject")
	public String reject(@RequestParam(required = false) Integer id, HttpSession session) {

		Connection c = findOwnPending(id, session, false);
		if (c != null)
			connectionRepo.delete(c);

		return "redirect:/student-notification";
	}

	// ================= 🧠 STATUS LOGIC =================
	private String getConnectionStatus(ChatUser me, ChatUser other) {

		Optional<Connection> sent = connectionRepo.findBySenderIdAndReceiverId(me.getId(), other.getId());

		Optional<Connection> received = connectionRepo.findByReceiverIdAndSenderId(me.getId(), other.getId());

		return statusOf(sent.orElse(null), received.orElse(null));
	}

	private String statusOf(Connection sent, Connection received) {

		if (sent != null) {
			if (sent.getStatus() == ConnectionStatus.PENDING)
				return "PENDING";
			if (sent.getStatus() == ConnectionStatus.ACCEPTED)
				return "CHAT";
		}

		if (received != null) {
			if (received.getStatus() == ConnectionStatus.PENDING)
				return "REQUEST_RECEIVED";
			if (received.getStatus() == ConnectionStatus.ACCEPTED)
				return "CHAT";
		}

		return "FOLLOW";
	}

	/** Search result rows for students (one batch of queries instead of 3 per student). */
	private void addStudentResults(List<Map<String, Object>> results, List<Student> students, Integer myStudentId,
			ChatUser me, boolean withRefId) {

		List<Student> others = students.stream().filter(s -> !s.getStudid().equals(myStudentId)).toList();
		if (others.isEmpty())
			return;

		Map<Integer, ChatUser> chatUsers = chatDirectory
				.getOrCreateAll(others.stream().map(Student::getStudid).toList(), UserType.STUDENT);

		// my connections, keyed by the other chat user's id (first one wins, like the Optional lookups)
		Map<Integer, Connection> sentTo = new HashMap<>();
		Map<Integer, Connection> receivedFrom = new HashMap<>();
		for (Connection c : connectionRepo.findAllInvolving(me.getId())) {
			if (c.getSender() != null && me.getId().equals(c.getSender().getId()) && c.getReceiver() != null)
				sentTo.putIfAbsent(c.getReceiver().getId(), c);
			if (c.getReceiver() != null && me.getId().equals(c.getReceiver().getId()) && c.getSender() != null)
				receivedFrom.putIfAbsent(c.getSender().getId(), c);
		}

		for (Student s : others) {

			ChatUser u = chatUsers.get(s.getStudid());

			Map<String, Object> map = new HashMap<>();
			map.put("id", u.getId());
			map.put("name", s.getFullname());
			map.put("type", "STUDENT");
			map.put("image", s.getProfileImage());
			map.put("status", statusOf(sentTo.get(u.getId()), receivedFrom.get(u.getId())));
			if (withRefId)
				map.put("refId", s.getStudid());
			results.add(map);
		}
	}

	/** Search result rows for teachers (batch chat-user + profile lookups). */
	private void addTeacherResults(List<Map<String, Object>> results, List<Teacher> teachers) {

		if (teachers.isEmpty())
			return;

		List<Integer> teacherIds = teachers.stream().map(Teacher::getTeacherId).toList();
		Map<Integer, ChatUser> chatUsers = chatDirectory.getOrCreateAll(teacherIds, UserType.TEACHER);

		Map<Integer, TeacherProfile> profiles = new HashMap<>();
		for (TeacherProfile p : teacherProfileRepo.findByTeacherTeacherIdIn(teacherIds))
			profiles.put(p.getTeacher().getTeacherId(), p);

		for (Teacher t : teachers) {

			ChatUser u = chatUsers.get(t.getTeacherId());
			TeacherProfile p = profiles.get(t.getTeacherId());

			Map<String, Object> map = new HashMap<>();
			map.put("id", u.getId());
			map.put("name", t.getFirstname() + " " + t.getLastname());
			map.put("type", "TEACHER");
			map.put("image", p != null ? p.getProfileImage() : null);
			map.put("status", "TEACHER"); // 🔥 FIX
			map.put("refId", t.getTeacherId()); // 🔥 IMPORTANT (for profile link)
			results.add(map);
		}
	}

	private ChatUser getOrCreate(Integer refId, UserType type) {

		return chatUserRepo.findByRefIdAndType(refId, type).orElseGet(() -> {

			ChatUser u = new ChatUser();
			u.setRefId(refId);
			u.setType(type);

			return chatUserRepo.save(u);
		});
	}

	@GetMapping("/student-search-ajax")
	@ResponseBody
	public List<Map<String, Object>> searchAjax(@RequestParam(required = false) String keyword, HttpSession session) {
		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null) {
			return new ArrayList<>();
		}

		ChatUser me = getOrCreate(studentId, UserType.STUDENT);
		List<Map<String, Object>> results = new ArrayList<>();

		List<Student> students;
		List<Teacher> teachers;

		if (keyword == null || keyword.trim().isEmpty()) {
			// no keyword: show a few suggestions
			students = studentRepo.findAll(PageRequest.of(0, 5)).getContent();
			teachers = teacherRepo.findAll(PageRequest.of(0, 5)).getContent();
		} else {
			keyword = keyword.trim();
			students = studentRepo.findByFullnameContainingIgnoreCase(keyword);
			teachers = teacherRepo.findByFirstnameContainingIgnoreCaseOrLastnameContainingIgnoreCase(keyword, keyword);
		}

		addStudentResults(results, students, studentId, me, true);
		addTeacherResults(results, teachers);

		return results;
	}

	@GetMapping("/student-profile-view")
	public String viewStudentProfile(@RequestParam(required = false) Integer id, HttpSession session, Model model) {

		Integer myId = (Integer) session.getAttribute("studentId");
		if (myId == null)
			return "redirect:/student-login";
		if (id == null)
			return "redirect:/student-search";

		Student student = studentRepo.findById(id).orElse(null);
		if (student == null)
			return "redirect:/student-search";

		ChatUser me = chatUserRepo.findByRefIdAndType(myId, UserType.STUDENT).orElse(null);
		ChatUser other = chatUserRepo.findByRefIdAndType(id, UserType.STUDENT).orElse(null);

		String status = "FOLLOW";

		if (me != null && other != null) {
			status = getConnectionStatus(me, other);
		}

		long connectionCount = other != null
				? connectionRepo.countByUserAndStatus(other.getId(), ConnectionStatus.ACCEPTED)
				: 0;

		model.addAttribute("student", student);
		model.addAttribute("status", status);
		model.addAttribute("connectionCount", connectionCount);
		model.addAttribute("chatUser", other);

		return "student-profile-view";
	}

}