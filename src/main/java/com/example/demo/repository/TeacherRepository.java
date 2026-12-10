package com.example.demo.repository;

import com.example.demo.enums.TeacherStatus;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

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
}
