package com.example.demo.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.example.demo.entity.StudentNotification;

public interface StudentNotificationRepository extends JpaRepository<StudentNotification, Long> {

	Page<StudentNotification> findByStudentId(Integer studentId, Pageable pageable);

	long countByStudentIdAndReadAtIsNull(Integer studentId);

	Optional<StudentNotification> findByIdAndStudentId(Long id, Integer studentId);

	@Transactional
	@Modifying
	@Query("UPDATE StudentNotification n SET n.readAt = :now WHERE n.studentId = :studentId AND n.readAt IS NULL")
	int markAllRead(@Param("studentId") Integer studentId, @Param("now") LocalDateTime now);

	@Transactional
	@Modifying
	@Query("DELETE FROM StudentNotification n WHERE n.createdAt < :before")
	int deleteOlderThan(@Param("before") LocalDateTime before);

	@Transactional
	@Modifying
	@Query("DELETE FROM StudentNotification n WHERE n.studentId = :studentId")
	int deleteByStudentId(@Param("studentId") Integer studentId);
}
