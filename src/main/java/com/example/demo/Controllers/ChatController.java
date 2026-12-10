package com.example.demo.Controllers;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.demo.entity.ChatMessage;
import com.example.demo.entity.ChatRoom;
import com.example.demo.entity.ChatUser;
import com.example.demo.entity.Connection;
import com.example.demo.entity.Enrollment;
import com.example.demo.Service.ChatDirectoryService;
import com.example.demo.enums.ConnectionStatus;
import com.example.demo.enums.UserType;
import com.example.demo.repository.ChatMessageRepository;
import com.example.demo.repository.ChatRoomRepository;
import com.example.demo.repository.ChatUserRepository;
import com.example.demo.repository.ConnectionRepository;
import com.example.demo.repository.EnrollmentRepository;

import jakarta.servlet.http.HttpSession;

@Controller
public class ChatController {

	@Autowired
	private ChatUserRepository chatUserRepo;

	@Autowired
	private ChatRoomRepository chatRoomRepo;

	@Autowired
	private ChatMessageRepository messageRepo;

	@Autowired
	private ConnectionRepository connectionRepo;

	@Autowired
	private EnrollmentRepository enrollmentRepo;

	@Autowired
	private ChatDirectoryService chatDirectory;

	@GetMapping("/student-chat")
	public String studentChat(@RequestParam(required = false) Integer userId, HttpSession session, Model model) {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null)
			return "redirect:/student-login";

		ChatUser me = getOrCreate(studentId, UserType.STUDENT);

		List<ChatUser> users = new ArrayList<>();

		List<Enrollment> enrollments = enrollmentRepo.findByStudentStudid(studentId);
		List<Integer> teacherIds = new ArrayList<>();
		for (Enrollment e : enrollments) {
			teacherIds.add(e.getCourse().getTeacher().getTeacherId());
		}
		Map<Integer, ChatUser> teacherUsers = chatDirectory.getOrCreateAll(teacherIds, UserType.TEACHER);
		for (Integer tid : teacherIds) {
			users.add(teacherUsers.get(tid));
		}
		
		List<ChatRoom> rooms = chatRoomRepo.findAllForUser(me.getId());

		for (ChatRoom r : rooms) {

		    ChatUser other = r.getUser1().getId().equals(me.getId())
		            ? r.getUser2()
		            : r.getUser1();

		    users.add(other);
		}

		List<Connection> connections = connectionRepo.findBySenderIdAndStatusOrReceiverIdAndStatus(me.getId(),
				ConnectionStatus.ACCEPTED, me.getId(), ConnectionStatus.ACCEPTED);

		for (Connection c : connections) {
			ChatUser other = c.getSender().getId().equals(me.getId()) ? c.getReceiver() : c.getSender();
			users.add(other);
		}

		ChatUser admin = chatUserRepo.findByRefIdAndType(1, UserType.ADMIN).orElse(null);
		if (admin != null)
			users.add(admin);

		users = users.stream().distinct().toList();

		ChatDirectoryService.Directory directory = chatDirectory.resolve(users);
		Map<Integer, String> nameMap = directory.nameMap();
		Map<Integer, String> imageMap = directory.imageMap();

		model.addAttribute("nameMap", nameMap);
		model.addAttribute("imageMap", imageMap);

		ChatUser selectedUser = null;
		List<ChatMessage> messages = new ArrayList<>();
		Integer roomId = null;
		boolean canChat = false;

		String selectedName = null;
		String selectedImage = null;

		if (userId != null) {

			selectedUser = chatUserRepo.findById(userId).orElse(null);

			if (selectedUser != null && selectedUser.getType() == UserType.TEACHER) {

				boolean enrolled = enrollmentRepo.existsByStudentStudidAndCourseTeacherTeacherId(studentId,
						selectedUser.getRefId());

				if (!enrolled) {
					model.addAttribute("notEnrolled", true);
				}
			}

			if (selectedUser != null) {

				canChat = isAllowed(me, selectedUser);

				if (canChat) {
					ChatRoom room = getRoom(me, selectedUser);
					roomId = room.getId();
					messages = messageRepo.findByChatRoomIdOrderByTimestampAsc(roomId);
				}

				selectedName = nameMap.get(selectedUser.getId());
				selectedImage = imageMap.get(selectedUser.getId());
			}
		}

		model.addAttribute("selectedUser", selectedUser);
		model.addAttribute("selectedName", selectedName);
		model.addAttribute("selectedImage", selectedImage);
		model.addAttribute("messages", messages);
		model.addAttribute("roomId", roomId);
		model.addAttribute("canChat", canChat);

		if (roomId != null) {
			for (ChatMessage msg : messages) {
				if (!msg.isSeen() && !msg.getSender().getId().equals(me.getId())) {
					msg.setSeen(true);
				}
			}
			messageRepo.saveAll(messages);
		}

		ChatDirectoryService.RoomSummary summary = chatDirectory.summarize(me, users);

		model.addAttribute("lastMessageMap", summary.lastMessageMap());
		model.addAttribute("timeMap", summary.timeMap());
		model.addAttribute("unreadMap", summary.unreadMap());
		model.addAttribute("users", users);
		session.setAttribute("chatUserId", me.getId());

		return "student-chat";
	}

	@PostMapping("/student/send")
	public String send(@RequestParam(required = false) Integer roomId, @RequestParam(required = false) String content,
			HttpSession session) {

		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null) {
			return "redirect:/student-login";
		}
		if (roomId == null) {
			return "redirect:/student-chat";
		}

		ChatUser sender = getOrCreate(studentId, UserType.STUDENT);
		ChatRoom room = chatRoomRepo.findById(roomId).orElse(null);

		// 🔒 the sender must be one of the two members of this room
		if (room == null || room.getUser1() == null || room.getUser2() == null
				|| !(sender.getId().equals(room.getUser1().getId()) || sender.getId().equals(room.getUser2().getId()))) {
			return "redirect:/student-chat";
		}

		ChatUser receiver = room.getUser1().getId().equals(sender.getId()) ? room.getUser2() : room.getUser1();

		if (receiver.getType() == UserType.TEACHER) {
			boolean enrolled = enrollmentRepo.existsByStudentStudidAndCourseTeacherTeacherId(studentId,
					receiver.getRefId());
			if (!enrolled) {
				return "redirect:/student-teacher-view?id=" + receiver.getRefId();
			}
		} else if (!isAllowed(sender, receiver)) {
			return "redirect:/student-chat?userId=" + receiver.getId();
		}

		if (content == null || content.isBlank()) {
			return "redirect:/student-chat?userId=" + receiver.getId();
		}
		String text = content.trim();
		if (text.length() > 5000) {
			text = text.substring(0, 5000);
		}

		ChatMessage msg = new ChatMessage();
		msg.setChatRoom(room);
		msg.setSender(sender);
		msg.setContent(text);
		msg.setTimestamp(LocalDateTime.now());

		messageRepo.save(msg);

		return "redirect:/student-chat?userId=" + receiver.getId();
	}

	@PostMapping("/chat/follow")
	public String follow(@RequestParam(required = false) Integer receiverId, HttpSession session) {

		Integer studentId = (Integer) session.getAttribute("studentId");

		if (studentId == null) {
			return "redirect:/student-login";
		}

		ChatUser sender = getOrCreate(studentId, UserType.STUDENT);
		ChatUser receiver = receiverId != null ? chatUserRepo.findById(receiverId).orElse(null) : null;

		if (receiver == null || receiver.getId().equals(sender.getId())) {
			return "redirect:/student-chat";
		}

		// prevent duplicate requests in either direction
		if (connectionRepo.findBetween(sender.getId(), receiver.getId()).isEmpty()) {
			Connection conn = new Connection();
			conn.setSender(sender);
			conn.setReceiver(receiver);
			conn.setStatus(ConnectionStatus.PENDING);

			connectionRepo.save(conn);
		}

		return "redirect:/student-chat";
	}

	private ChatUser getOrCreate(Integer refId, UserType type) {

		return chatUserRepo.findByRefIdAndType(refId, type).orElseGet(() -> {
			ChatUser u = new ChatUser();
			u.setRefId(refId);
			u.setType(type);
			return chatUserRepo.save(u);
		});
	}

	private ChatRoom getRoom(ChatUser a, ChatUser b) {

		Optional<ChatRoom> r = chatRoomRepo.findChatRoom(a.getId(), b.getId());

		if (r.isPresent())
			return r.get();

		ChatRoom room = new ChatRoom();
		room.setUser1(a);
		room.setUser2(b);

		return chatRoomRepo.save(room);
	}

	private boolean isAllowed(ChatUser me, ChatUser other) {

		if (other.getType() == UserType.ADMIN)
			return true;

		if (other.getType() == UserType.TEACHER) {
			return true;
		}

		return connectionRepo.findBetween(me.getId(), other.getId()).stream()
				.anyMatch(c -> c.getStatus() == ConnectionStatus.ACCEPTED);
	}
//
//	private String getStatus(ChatUser me, ChatUser other) {
//
//		Optional<Connection> c = connectionRepo.findBySenderIdAndReceiverIdOrSenderIdAndReceiverId(me.getId(),
//				other.getId(), other.getId(), me.getId());
//
//		if (c.isEmpty())
//			return "FOLLOW";
//		if (c.get().getStatus() == ConnectionStatus.PENDING)
//			return "PENDING";
//
//		return "CHAT";
//	}
}