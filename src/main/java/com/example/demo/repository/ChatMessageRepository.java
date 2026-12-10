package com.example.demo.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.example.demo.entity.ChatMessage;

import jakarta.mail.Message;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Integer> {

    List<ChatMessage> findByChatRoomIdOrderByTimestampAsc(Integer chatRoomId);
    long countByChatRoomIdAndSeenFalseAndSenderIdNot(Integer chatRoomId, Integer myId);
	
	
	ChatMessage findTop1ByChatRoomIdOrderByTimestampDesc(Integer chatRoomId);

	/** [roomId, unreadCount] for each of the given rooms that has unread messages not sent by me. */
	@Query("""
        SELECT m.chatRoom.id, COUNT(m)
        FROM ChatMessage m
        WHERE m.chatRoom.id IN :roomIds
          AND m.seen = false
          AND m.sender.id <> :me
        GROUP BY m.chatRoom.id
    """)
	List<Object[]> countUnreadByRoom(Collection<Integer> roomIds, Integer me);

	/** Latest message(s) of each of the given rooms (ties on timestamp may return more than one per room). */
	@Query("""
        SELECT m FROM ChatMessage m
        WHERE m.chatRoom.id IN :roomIds
          AND m.timestamp = (SELECT MAX(m2.timestamp) FROM ChatMessage m2 WHERE m2.chatRoom = m.chatRoom)
    """)
	List<ChatMessage> findLatestByRoomIds(Collection<Integer> roomIds);

	void deleteByChatRoom_Id(Integer chatRoomId);

	void deleteBySender_Id(Integer senderId);
}
