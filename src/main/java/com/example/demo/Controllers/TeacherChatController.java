package com.example.demo.Controllers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.demo.entity.ChatMessage;
import com.example.demo.entity.ChatRoom;
import com.example.demo.entity.ChatUser;
import com.example.demo.entity.Teacher;
import com.example.demo.Service.ChatDirectoryService;
import com.example.demo.enums.UserType;
import com.example.demo.repository.ChatMessageRepository;
import com.example.demo.repository.ChatRoomRepository;
import com.example.demo.repository.ChatUserRepository;
import com.example.demo.repository.EnrollmentRepository;
import com.example.demo.repository.TeacherRepository;

import jakarta.servlet.http.HttpSession;

@Controller
public class TeacherChatController {

	@Autowired
	private ChatUserRepository chatUserRepo;

	@Autowired
	private ChatRoomRepository chatRoomRepo;

	@Autowired
	private ChatMessageRepository messageRepo;

	@Autowired
	private EnrollmentRepository enrollmentRepo;

	@Autowired
	private TeacherRepository teacherRepo;

	@Autowired
	private ChatDirectoryService chatDirectory;

	@GetMapping("/teacher-chat")
	public String teacherChat(@RequestParam(required = false) Integer userId, Model model, HttpSession session) {

	    Integer teacherId = (Integer) session.getAttribute("teacherId");
	    Teacher teacher = teacherId == null ? null : teacherRepo.findById(teacherId).orElse(null);

	    if (teacher == null) {
	        session.invalidate();
	        return "redirect:/teacher-auth";
	    }

	    ChatUser me = getOrCreateTeacher(teacherId);
	    session.setAttribute("chatUserId", me.getId());

	    List<ChatUser> users = new ArrayList<>();

	    // ================= ✅ 1. ENROLLED STUDENTS =================
	    List<Integer> studentIds = new ArrayList<>();
	    for (var e : enrollmentRepo.findByTeacherId(teacherId)) {
	        studentIds.add(e.getStudent().getStudid());
	    }
	    Map<Integer, ChatUser> studentUsers = chatDirectory.getOrCreateAll(studentIds, UserType.STUDENT);
	    for (Integer sid : studentIds) {
	        users.add(studentUsers.get(sid));
	    }

	    // ================= ✅ 2. ADMIN =================
	    ChatUser admin = chatUserRepo.findByRefIdAndType(1, UserType.ADMIN).orElse(null);
	    if (admin != null)
	        users.add(admin);

	    // ================= ✅ 3. ADD CHAT USERS (IMPORTANT FIX) =================
	    List<ChatRoom> rooms = chatRoomRepo.findAllForUser(me.getId());

	    for (ChatRoom r : rooms) {

	        ChatUser other = r.getUser1().getId().equals(me.getId())
	                ? r.getUser2()
	                : r.getUser1();

	        users.add(other);
	    }

	    // ================= ✅ REMOVE DUPLICATES =================
	    users = new ArrayList<>(new java.util.LinkedHashSet<>(users));

	    // ================= ✅ 4. NAME + IMAGE MAP (FIXED ORDER) =================
	    ChatDirectoryService.Directory directory = chatDirectory.resolve(users);
	    Map<Integer, String> nameMap = directory.nameMap();
	    Map<Integer, String> imageMap = directory.imageMap();

	    // fallbacks for chat users whose student / teacher record no longer exists
	    for (ChatUser u : users) {
	        if (nameMap.containsKey(u.getId()))
	            continue;
	        if (u.getType() == UserType.STUDENT) {
	            nameMap.put(u.getId(), "Student");
	            imageMap.put(u.getId(), "/images/default.jpg");
	        } else if (u.getType() == UserType.TEACHER) {
	            nameMap.put(u.getId(), "Teacher");
	        }
	    }

	    // ================= ✅ 5. SELECTED USER =================
	    ChatUser selectedUser = null;
	    List<ChatMessage> messages = new ArrayList<>();
	    Integer roomId = null;

	    String selectedName = null;
	    String selectedImage = null;

	    if (userId != null) {

	        selectedUser = chatUserRepo.findById(userId).orElse(null);

	        if (selectedUser != null) {

	            ChatRoom room = getRoom(me, selectedUser);
	            roomId = room.getId();

	            messages = messageRepo.findByChatRoomIdOrderByTimestampAsc(roomId);

	            selectedName = nameMap.get(selectedUser.getId());
	            selectedImage = imageMap.get(selectedUser.getId());
	        }
	    }

	    // ================= ✅ 6. MARK SEEN =================
	    if (roomId != null) {
	        for (ChatMessage msg : messages) {
	            if (!msg.isSeen() && !msg.getSender().getId().equals(me.getId())) {
	                msg.setSeen(true);
	            }
	        }
	        messageRepo.saveAll(messages);
	    }

	    // safety check
	    if (userId != null && selectedUser == null) {
	        return "redirect:/teacher-chat";
	    }

	    // ================= ✅ 7. UNREAD + LAST MESSAGE =================
	    ChatDirectoryService.RoomSummary summary = chatDirectory.summarize(me, users);

	    // ================= ✅ FINAL MODEL =================
	    model.addAttribute("nameMap", nameMap);
	    model.addAttribute("imageMap", imageMap);
	    model.addAttribute("lastMessageMap", summary.lastMessageMap());
	    model.addAttribute("timeMap", summary.timeMap());
	    model.addAttribute("unreadMap", summary.unreadMap());
	    model.addAttribute("teacher", teacher);
	    model.addAttribute("users", users);
	    model.addAttribute("selectedUser", selectedUser);
	    model.addAttribute("selectedName", selectedName);
	    model.addAttribute("selectedImage", selectedImage);
	    model.addAttribute("messages", messages);
	    model.addAttribute("roomId", roomId);

	    return "teacher-chat";
	}

	@PostMapping("/teacher/send")
	public String sendTeacher(@RequestParam Integer roomId, @RequestParam String content, HttpSession session) {

		// derive the sender from the logged-in teacher, not from a loose session value
		Integer teacherId = (Integer) session.getAttribute("teacherId");
		if (teacherId == null)
			return "redirect:/teacher-auth";

		ChatUser sender = getOrCreateTeacher(teacherId);
		Integer senderId = sender.getId();
		ChatRoom room = chatRoomRepo.findById(roomId).orElse(null);

		if (room == null)
			return "redirect:/teacher-chat";

		// only participants of the room may post into it
		if (!senderId.equals(room.getUser1().getId()) && !senderId.equals(room.getUser2().getId()))
			return "redirect:/teacher-chat";

		if (content == null || content.isBlank())
			return "redirect:/teacher-chat";

		ChatMessage msg = new ChatMessage();
		msg.setChatRoom(room);
		msg.setSender(sender);
		msg.setContent(content);
		msg.setTimestamp(java.time.LocalDateTime.now());

		messageRepo.save(msg);

		Integer otherId = room.getUser1().getId().equals(senderId) ? room.getUser2().getId() : room.getUser1().getId();

		return "redirect:/teacher-chat?userId=" + otherId;
	}

	private ChatUser getOrCreateTeacher(Integer id) {
		return chatUserRepo.findByRefIdAndType(id, UserType.TEACHER).orElseGet(() -> {
			ChatUser u = new ChatUser();
			u.setRefId(id);
			u.setType(UserType.TEACHER);
			return chatUserRepo.save(u);
		});
	}

	private ChatRoom getRoom(ChatUser a, ChatUser b) {
		return chatRoomRepo.findChatRoom(a.getId(), b.getId()).orElseGet(() -> {
			ChatRoom r = new ChatRoom();
			r.setUser1(a);
			r.setUser2(b);
			return chatRoomRepo.save(r);
		});
	}
}