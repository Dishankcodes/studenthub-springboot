package com.example.demo.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.demo.entity.Student;

public interface StudentRepository extends JpaRepository<Student, Integer> {

	boolean existsByEmail(String email);

	Optional<Student> findByEmail(String email);

	Optional<Student> findFirstByEmailIgnoreCase(String email);

	List<Student> findByFullnameContainingIgnoreCase(String keyword);

	/** Admin student list. Pass lower-cased terms; an empty string means "any". */
	@Query("""
			SELECT s FROM Student s
			WHERE (:q = '' OR LOWER(s.fullname) LIKE CONCAT('%', :q, '%')
			               OR LOWER(s.email) LIKE CONCAT('%', :q, '%')
			               OR LOWER(s.college) LIKE CONCAT('%', :q, '%'))
			  AND (:college = '' OR LOWER(s.college) LIKE CONCAT('%', :college, '%'))
			""")
	Page<Student> searchForAdmin(@Param("q") String q, @Param("college") String college, Pageable pageable);

	@Query("SELECT DISTINCT s.college FROM Student s WHERE s.college IS NOT NULL AND s.college <> '' ORDER BY s.college")
	List<String> findDistinctColleges();
}
