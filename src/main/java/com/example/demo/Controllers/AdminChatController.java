package com.example.demo.Controllers;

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
import com.example.demo.Service.ChatDirectoryService;
import com.example.demo.enums.UserType;
import com.example.demo.repository.ChatMessageRepository;
import com.example.demo.repository.ChatRoomRepository;
import com.example.demo.repository.ChatUserRepository;

import jakarta.servlet.http.HttpSession;

@Controller
public class AdminChatController {

	@Autowired
	private ChatUserRepository chatUserRepo;
	
	@Autowired
	private ChatRoomRepository chatRoomRepo;
	
	@Autowired
	private ChatMessageRepository messageRepo;
	
	@Autowired
	private ChatDirectoryService chatDirectory;

	private ChatUser getAdmin() {
		return chatUserRepo.findByRefIdAndType(1, UserType.ADMIN).orElseGet(() -> {
			ChatUser u = new ChatUser();
			u.setRefId(1);
			u.setType(UserType.ADMIN);
			return chatUserRepo.save(u);
		});
	}

	@GetMapping("/admin-chat")
	public String adminChat(@RequestParam(required = false) Integer userId, Model model, HttpSession session) {

		ChatUser me = getAdmin();
		session.setAttribute("chatUserId", me.getId());

		List<ChatUser> users = chatUserRepo.findAll();
		users.removeIf(u -> u.getType() == UserType.ADMIN);

		ChatDirectoryService.Directory directory = chatDirectory.resolve(users);
		Map<Integer, String> nameMap = directory.nameMap();
		Map<Integer, String> imageMap = directory.imageMap();

		model.addAttribute("nameMap", nameMap);
		model.addAttribute("imageMap", imageMap);

		ChatUser selectedUser = null;
		List<ChatMessage> messages = new ArrayList<>();
		Integer roomId = null;

		String selectedName = null;
		String selectedImage = null;

		if (userId != null) {

		    ChatUser tempUser = chatUserRepo.findById(userId).orElse(null);

		    if (tempUser != null) {

		        selectedUser = tempUser; // ✅ assign once

		        // 🔥 FIXED ROOM LOGIC (NO LAMBDA)
		        ChatRoom room;
		        Optional<ChatRoom> roomOpt = chatRoomRepo.findChatRoom(me.getId(), selectedUser.getId());

		        if (roomOpt.isPresent()) {
		            room = roomOpt.get();
		        } else {
		            room = new ChatRoom();
		            room.setUser1(me);
		            room.setUser2(selectedUser);
		            room = chatRoomRepo.save(room);
		        }

		        roomId = room.getId();
		        messages = messageRepo.findByChatRoomIdOrderByTimestampAsc(roomId);

		        selectedName = nameMap.get(selectedUser.getId());
		        selectedImage = imageMap.get(selectedUser.getId());
		    }
		}
		
		if (roomId != null) {
            for (ChatMessage msg : messages) {
                if (!msg.isSeen() && !msg.getSender().getId().equals(me.getId())) {
                    msg.setSeen(true);
                }
            }
            messageRepo.saveAll(messages);
        }

		ChatDirectoryService.RoomSummary summary = chatDirectory.summarize(me, users);

		model.addAttribute("unreadMap", summary.unreadMap());
		model.addAttribute("lastMessageMap", summary.lastMessageMap());
		model.addAttribute("timeMap", summary.timeMap());
		model.addAttribute("users", users);
		model.addAttribute("selectedUser", selectedUser);
		model.addAttribute("selectedName", selectedName);
		model.addAttribute("selectedImage", selectedImage);
		model.addAttribute("messages", messages);
		model.addAttribute("roomId", roomId);

		return "admin-chat";
	}

	@PostMapping("/admin/send")
	public String sendAdmin(@RequestParam Integer roomId, @RequestParam String content, HttpSession session) {

		// the admin always chats as the admin chat user (session value may be missing or stale)
		ChatUser sender = getAdmin();
		Integer senderId = sender.getId();
		session.setAttribute("chatUserId", senderId);

		ChatRoom room = chatRoomRepo.findById(roomId).orElse(null);

		if (room == null || content == null || content.isBlank())
			return "redirect:/admin-chat";

		// only allow posting into rooms the admin is part of
		boolean member = (room.getUser1() != null && senderId.equals(room.getUser1().getId()))
				|| (room.getUser2() != null && senderId.equals(room.getUser2().getId()));
		if (!member)
			return "redirect:/admin-chat";

		ChatMessage msg = new ChatMessage();
		msg.setChatRoom(room);
		msg.setSender(sender);
		msg.setContent(content);
		msg.setTimestamp(java.time.LocalDateTime.now());

		messageRepo.save(msg);

		Integer otherId = room.getUser1().getId().equals(senderId) ? room.getUser2().getId() : room.getUser1().getId();

		return "redirect:/admin-chat?userId=" + otherId;
	}
}