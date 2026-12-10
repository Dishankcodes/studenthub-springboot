package com.example.demo.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.demo.entity.Internships;

public interface InternshipRepository extends JpaRepository<Internships, Integer> {

	long countByHasTestTrue();

	/** Admin list: keyword matches title or required course; location is a substring match. Pass lower-case terms. */
	@Query(value = """
			SELECT i FROM Internships i LEFT JOIN i.requiredCourse c
			WHERE (:kw = '' OR LOWER(i.title) LIKE CONCAT('%', :kw, '%') OR LOWER(c.title) LIKE CONCAT('%', :kw, '%'))
			  AND (:loc = '' OR LOWER(i.location) LIKE CONCAT('%', :loc, '%'))
			""", countQuery = """
			SELECT COUNT(i) FROM Internships i LEFT JOIN i.requiredCourse c
			WHERE (:kw = '' OR LOWER(i.title) LIKE CONCAT('%', :kw, '%') OR LOWER(c.title) LIKE CONCAT('%', :kw, '%'))
			  AND (:loc = '' OR LOWER(i.location) LIKE CONCAT('%', :loc, '%'))
			""")
	Page<Internships> searchForAdmin(@Param("kw") String keyword, @Param("loc") String location, Pageable pageable);
}
