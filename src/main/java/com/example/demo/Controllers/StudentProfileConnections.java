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

import com.example.demo.Service.ChatDirectoryService;
import com.example.demo.entity.ChatUser;
import com.example.demo.entity.Connection;
import com.example.demo.enums.ConnectionStatus;
import com.example.demo.enums.UserType;
import com.example.demo.repository.ChatUserRepository;
import com.example.demo.repository.ConnectionRepository;

import jakarta.servlet.http.HttpSession;

@Controller
public class StudentProfileConnections {

	@Autowired
	private ConnectionRepository connectionRepo;

	@Autowired
	private ChatUserRepository chatUserRepo;

	@Autowired
	private ChatDirectoryService chatDirectory;

	@GetMapping("/student-connections")
	public String viewConnections(HttpSession session, Model model) {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null)
			return "redirect:/student-login";

		ChatUser me = chatUserRepo.findByRefIdAndType(studentId, UserType.STUDENT).orElse(null);

		List<ChatUser> list = new ArrayList<>();

		if (me != null) {
			List<Connection> connections = connectionRepo.findBySenderIdAndStatusOrReceiverIdAndStatus(me.getId(),
					ConnectionStatus.ACCEPTED, me.getId(), ConnectionStatus.ACCEPTED);

			for (Connection c : connections) {
				if (c.getSender() == null || c.getReceiver() == null)
					continue;

				ChatUser other = c.getSender().getId().equals(me.getId()) ? c.getReceiver() : c.getSender();

				list.add(other);
			}
		}

		// names / images resolved in batch (no query per contact)
		ChatDirectoryService.Directory directory = chatDirectory.resolve(list);
		Map<Integer, String> nameMap = directory.nameMap();
		Map<Integer, String> imageMap = directory.imageMap();

		model.addAttribute("connections", list);
		model.addAttribute("nameMap", nameMap);
		model.addAttribute("imageMap", imageMap);

		return "student-connections";
	}

	@PostMapping("/connection/remove")
	public String removeConnection(@RequestParam(required = false) Integer userId, HttpSession session) {

		Integer studentId = (Integer) session.getAttribute("studentId");
		if (studentId == null)
			return "redirect:/student-login";

		if (userId == null)
			return "redirect:/student-connections";

		ChatUser me = chatUserRepo.findByRefIdAndType(studentId, UserType.STUDENT).orElse(null);
		ChatUser other = chatUserRepo.findById(userId).orElse(null);

		if (me == null || other == null)
			return "redirect:/student-connections";

		// only connections the logged-in student is part of; a list so duplicate rows can't cause an exception
		List<Connection> between = connectionRepo.findBetween(me.getId(), other.getId());
		if (!between.isEmpty())
			connectionRepo.deleteAll(between);

		return "redirect:/student-connections";
	}
}
