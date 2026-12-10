package com.example.demo.repository;

import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.example.demo.entity.AdminAuditLog;

public interface AdminAuditLogRepository extends JpaRepository<AdminAuditLog, Long> {

	/** q is lower-cased; '' = everything. Newest first. */
	@Query("""
			SELECT a FROM AdminAuditLog a
			WHERE (:q = '' OR LOWER(a.action) LIKE CONCAT('%', :q, '%')
			               OR LOWER(a.adminEmail) LIKE CONCAT('%', :q, '%')
			               OR LOWER(a.details) LIKE CONCAT('%', :q, '%'))
			ORDER BY a.id DESC
			""")
	Page<AdminAuditLog> search(@Param("q") String q, Pageable pageable);

	@Transactional
	@Modifying
	@Query("DELETE FROM AdminAuditLog a WHERE a.createdAt < :before")
	int deleteOlderThan(@Param("before") LocalDateTime before);
}
