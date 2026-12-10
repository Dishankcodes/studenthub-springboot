package com.example.demo.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.example.demo.entity.PasswordResetCode;

public interface PasswordResetCodeRepository extends JpaRepository<PasswordResetCode, Long> {

	Optional<PasswordResetCode> findTopByEmailOrderByIdDesc(String email);

	@Transactional
	@Modifying
	@Query("DELETE FROM PasswordResetCode r WHERE r.email = :email")
	void deleteAllForEmail(@Param("email") String email);

	@Transactional
	@Modifying
	@Query("DELETE FROM PasswordResetCode r WHERE r.expiresAt < :now")
	int deleteExpired(@Param("now") LocalDateTime now);
}
