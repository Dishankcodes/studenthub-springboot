package com.example.demo.repository;

import com.example.demo.enums.TeacherStatus;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.demo.entity.Teacher;

public interface TeacherRepository extends JpaRepository<Teacher, Integer> {

	boolean existsByEmail(String email);

	boolean existsByPhoneno(String phoneno);

	Teacher findByemail(String email);

	List<Teacher> findByFirstnameContainingIgnoreCaseOrLastnameContainingIgnoreCase(String keyword, String keyword2);

	/** Teachers with their (optional) profile loaded in the same query. */
	@Query("SELECT DISTINCT t FROM Teacher t LEFT JOIN FETCH t.profile WHERE t.teacherId IN :ids")
	List<Teacher> findAllWithProfileByIdIn(Collection<Integer> ids);

	long countByStatus(TeacherStatus status);

	/**
	 * Admin instructor list. q is lower-cased ('' = any), status null = any.
	 * The profile is fetched in the same query; otherwise the one-to-one would
	 * cost an extra query per row.
	 */
	@Query(value = """
			SELECT t FROM Teacher t LEFT JOIN FETCH t.profile
			WHERE (:q = '' OR LOWER(CONCAT(t.firstname, ' ', t.lastname)) LIKE CONCAT('%', :q, '%')
			               OR LOWER(t.email) LIKE CONCAT('%', :q, '%')
			               OR t.phoneno LIKE CONCAT('%', :q, '%'))
			  AND (:status IS NULL OR t.status = :status)
			""", countQuery = """
			SELECT COUNT(t) FROM Teacher t
			WHERE (:q = '' OR LOWER(CONCAT(t.firstname, ' ', t.lastname)) LIKE CONCAT('%', :q, '%')
			               OR LOWER(t.email) LIKE CONCAT('%', :q, '%')
			               OR t.phoneno LIKE CONCAT('%', :q, '%'))
			  AND (:status IS NULL OR t.status = :status)
			""")
	Page<Teacher> searchForAdmin(@Param("q") String q, @Param("status") TeacherStatus status, Pageable pageable);
}
