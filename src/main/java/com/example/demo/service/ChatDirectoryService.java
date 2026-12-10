package com.example.demo.service;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.example.demo.entity.ChatMessage;
import com.example.demo.entity.ChatRoom;
import com.example.demo.entity.ChatUser;
import com.example.demo.entity.Student;
import com.example.demo.entity.Teacher;
import com.example.demo.entity.TeacherProfile;
import com.example.demo.enums.UserType;
import com.example.demo.repository.ChatMessageRepository;
import com.example.demo.repository.ChatRoomRepository;
import com.example.demo.repository.ChatUserRepository;
import com.example.demo.repository.StudentRepository;
import com.example.demo.repository.TeacherRepository;

/**
 * Batch lookups for chat screens: display names / images of chat users and the
 * per-contact room summary (unread count, last message, time). Each method runs a
 * fixed number of queries regardless of how many contacts there are.
 */
@Service
public class ChatDirectoryService {

	public static final String ADMIN_NAME = "Support Admin";
	public static final String ADMIN_IMAGE = "/images/admin-avatar.png";
	private static final String NO_MESSAGE = "Start chat...";

	@Autowired
	private StudentRepository studentRepo;

	@Autowired
	private TeacherRepository teacherRepo;

	@Autowired
	private ChatRoomRepository chatRoomRepo;

	@Autowired
	private ChatMessageRepository messageRepo;

	@Autowired
	private ChatUserRepository chatUserRepo;

	/** Name and image maps keyed by chat user id. */
	public record Directory(Map<Integer, String> nameMap, Map<Integer, String> imageMap) {
	}

	/** Room summary maps keyed by the other chat user's id. */
	public record RoomSummary(Map<Integer, Long> unreadMap, Map<Integer, String> lastMessageMap,
			Map<Integer, String> timeMap) {
	}

	/**
	 * Chat users for the given ref ids of one type, creating the missing ones.
	 * Returns a map refId -> ChatUser (two queries at most).
	 */
	public Map<Integer, ChatUser> getOrCreateAll(Collection<Integer> refIds, UserType type) {
		Map<Integer, ChatUser> byRef = new HashMap<>();
		Set<Integer> ids = new LinkedHashSet<>();
		for (Integer id : refIds)
			if (id != null)
				ids.add(id);
		if (ids.isEmpty())
			return byRef;

		for (ChatUser u : chatUserRepo.findByRefIdInAndType(ids, type))
			byRef.put(u.getRefId(), u);

		List<ChatUser> missing = new ArrayList<>();
		for (Integer id : ids) {
			if (!byRef.containsKey(id)) {
				ChatUser u = new ChatUser();
				u.setRefId(id);
				u.setType(type);
				missing.add(u);
			}
		}
		if (!missing.isEmpty()) {
			for (ChatUser u : chatUserRepo.saveAll(missing))
				byRef.put(u.getRefId(), u);
		}
		return byRef;
	}

	/**
	 * Students: name + profile image. Teachers: "first last" + profile image (only
	 * when a profile exists). Admin: "Support Admin" + admin avatar. Users whose
	 * student/teacher record no longer exists get no entry.
	 */
	public Directory resolve(Collection<ChatUser> users) {
		Map<Integer, String> nameMap = new HashMap<>();
		Map<Integer, String> imageMap = new HashMap<>();

		Set<Integer> studentIds = new HashSet<>();
		Set<Integer> teacherIds = new HashSet<>();
		for (ChatUser u : users) {
			if (u == null || u.getRefId() == null)
				continue;
			if (u.getType() == UserType.STUDENT)
				studentIds.add(u.getRefId());
			else if (u.getType() == UserType.TEACHER)
				teacherIds.add(u.getRefId());
		}

		Map<Integer, Student> students = new HashMap<>();
		if (!studentIds.isEmpty()) {
			for (Student s : studentRepo.findAllById(studentIds))
				students.put(s.getStudid(), s);
		}

		Map<Integer, Teacher> teachers = new HashMap<>();
		if (!teacherIds.isEmpty()) {
			for (Teacher t : teacherRepo.findAllWithProfileByIdIn(teacherIds))
				teachers.put(t.getTeacherId(), t);
		}

		for (ChatUser u : users) {
			if (u == null)
				continue;
			if (u.getType() == UserType.STUDENT) {
				Student s = students.get(u.getRefId());
				if (s != null) {
					nameMap.put(u.getId(), s.getFullname());
					imageMap.put(u.getId(), s.getProfileImage());
				}
			} else if (u.getType() == UserType.TEACHER) {
				Teacher t = teachers.get(u.getRefId());
				if (t != null) {
					nameMap.put(u.getId(), t.getFirstname() + " " + t.getLastname());
					TeacherProfile p = t.getProfile();
					if (p != null)
						imageMap.put(u.getId(), p.getProfileImage());
				}
			} else if (u.getType() == UserType.ADMIN) {
				nameMap.put(u.getId(), ADMIN_NAME);
				imageMap.put(u.getId(), ADMIN_IMAGE);
			}
		}

		return new Directory(nameMap, imageMap);
	}

	/**
	 * For each contact: unread count (messages not sent by {@code me} and not yet
	 * seen, 0 when no room), last message content ("Start chat..." when none) and
	 * its HH:mm time ("" when none). Three queries in total.
	 */
	public RoomSummary summarize(ChatUser me, Collection<ChatUser> contacts) {
		Integer myId = me.getId();

		// other user's id -> room id
		Map<Integer, Integer> roomByOther = new HashMap<>();
		for (ChatRoom r : chatRoomRepo.findAllForUser(myId)) {
			Integer u1 = r.getUser1() != null ? r.getUser1().getId() : null;
			Integer u2 = r.getUser2() != null ? r.getUser2().getId() : null;
			Integer other = myId.equals(u1) ? u2 : u1;
			// keep the first room found per contact (matches findChatRoom returning a single room)
			if (other != null)
				roomByOther.putIfAbsent(other, r.getId());
		}

		Set<Integer> roomIds = new HashSet<>();
		for (ChatUser u : contacts) {
			Integer roomId = roomByOther.get(u.getId());
			if (roomId != null)
				roomIds.add(roomId);
		}

		Map<Integer, Long> unreadByRoom = new HashMap<>();
		Map<Integer, ChatMessage> lastByRoom = new HashMap<>();
		if (!roomIds.isEmpty()) {
			for (Object[] row : messageRepo.countUnreadByRoom(roomIds, myId))
				unreadByRoom.put((Integer) row[0], ((Number) row[1]).longValue());

			for (ChatMessage m : messageRepo.findLatestByRoomIds(roomIds)) {
				Integer roomId = m.getChatRoom().getId();
				ChatMessage prev = lastByRoom.get(roomId);
				// on identical timestamps prefer the higher id (the later insert)
				if (prev == null || (m.getId() != null && prev.getId() != null && m.getId() > prev.getId()))
					lastByRoom.put(roomId, m);
			}
		}

		Map<Integer, Long> unreadMap = new HashMap<>();
		Map<Integer, String> lastMessageMap = new HashMap<>();
		Map<Integer, String> timeMap = new HashMap<>();

		for (ChatUser u : contacts) {
			Integer roomId = roomByOther.get(u.getId());
			unreadMap.put(u.getId(), roomId == null ? 0L : unreadByRoom.getOrDefault(roomId, 0L));

			ChatMessage m = roomId == null ? null : lastByRoom.get(roomId);
			if (m != null) {
				lastMessageMap.put(u.getId(), m.getContent());
				timeMap.put(u.getId(), m.getTimestamp().toLocalTime().toString().substring(0, 5));
			} else {
				lastMessageMap.put(u.getId(), NO_MESSAGE);
				timeMap.put(u.getId(), "");
			}
		}

		return new RoomSummary(unreadMap, lastMessageMap, timeMap);
	}
}
