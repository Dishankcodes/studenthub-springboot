package com.example.demo.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.demo.entity.Connection;
import com.example.demo.enums.ConnectionStatus;

public interface ConnectionRepository extends JpaRepository<Connection, Integer> {

	// 🔍 find connection between two users

	Optional<Connection> findBySenderIdAndReceiverIdOrSenderIdAndReceiverId(Integer s1, Integer r1, Integer s2,
			Integer r2);

	// 👥 get all accepted connections
	List<Connection> findBySenderIdAndStatusOrReceiverIdAndStatus(Integer senderId, ConnectionStatus status1,
			Integer receiverId, ConnectionStatus status2);

	Optional<Connection> findBySenderIdAndReceiverId(Integer senderId, Integer receiverId);

	Optional<Connection> findByReceiverIdAndSenderId(Integer receiverId, Integer senderId);

	List<Connection> findByReceiverIdAndStatus(Integer receiverId, ConnectionStatus status);

	List<Connection> findBySenderIdAndStatus(Integer senderId, ConnectionStatus status);

	Long countByReceiverIdAndStatus(Integer id, ConnectionStatus pending);

	long countBySenderRefIdOrReceiverRefId(Integer id, Integer id2);

	void deleteBySender_IdOrReceiver_Id(Integer senderId, Integer receiverId);

	/** All connections between two chat users, in either direction. */
	@Query("SELECT c FROM Connection c WHERE (c.sender.id = :a AND c.receiver.id = :b) OR (c.sender.id = :b AND c.receiver.id = :a)")
	List<Connection> findBetween(@Param("a") Integer a, @Param("b") Integer b);

	/** Number of connections of one chat user (as sender or receiver) with the given status. */
	@Query("SELECT COUNT(c) FROM Connection c WHERE c.status = :status AND (c.sender.id = :userId OR c.receiver.id = :userId)")
	long countByUserAndStatus(@Param("userId") Integer userId, @Param("status") ConnectionStatus status);

	/** Every connection the chat user is part of (as sender or receiver), with both users loaded. */
	@Query("SELECT c FROM Connection c JOIN FETCH c.sender JOIN FETCH c.receiver WHERE c.sender.id = :userId OR c.receiver.id = :userId")
	List<Connection> findAllInvolving(@Param("userId") Integer userId);
}
