package com.example.demo.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.demo.dto.AdminCourseSummaryDTO;
import com.example.demo.entity.Course;
import com.example.demo.enums.CourseStatus;
import com.example.demo.enums.CourseType;

public interface CourseRepository extends JpaRepository<Course, Integer> {

	//
	List<Course> findByTeacherTeacherId(Integer teacherId);

	List<Course> findByStatus(CourseStatus status);

	List<Course> findByTeacherTeacherIdAndStatusNot(Integer teacherId, CourseStatus status);

	boolean existsByTeacherTeacherIdAndTitleAndStatusNot(Integer teacherId, String title, CourseStatus status);

	@Query("""
			    SELECT DISTINCT c
			    FROM Course c
			    LEFT JOIN FETCH c.modules m
			    LEFT JOIN FETCH m.lessons l
			    LEFT JOIN FETCH l.quiz
			    WHERE c.id = :id
			""")

	List<Course> findAllWithStructure(@Param("id") Integer id);

	/**
	 * Admin course list, one page at a time. q is lower-cased ('' = any) and matches
	 * the title or the instructor; status/type null = any. Newest first.
	 */
	@Query(value = """
			SELECT new com.example.demo.dto.AdminCourseSummaryDTO(
			    c.courseId,
			    c.title,
			    CONCAT(t.firstname, ' ', t.lastname),
			    c.status,
			    c.type,
			    c.price,
			    COUNT(DISTINCT m.moduleId),
			    COUNT(DISTINCT l.lessonId),
			    COUNT(DISTINCT q.quizId)
			)
			FROM Course c
			LEFT JOIN c.teacher t
			LEFT JOIN c.modules m
			LEFT JOIN m.lessons l
			LEFT JOIN l.quiz q
			WHERE (:q = '' OR LOWER(c.title) LIKE CONCAT('%', :q, '%')
			               OR LOWER(CONCAT(t.firstname, ' ', t.lastname)) LIKE CONCAT('%', :q, '%'))
			  AND (:status IS NULL OR c.status = :status)
			  AND (:type IS NULL OR c.type = :type)
			GROUP BY c.courseId, c.title, t.firstname, t.lastname, c.status, c.type, c.price
			ORDER BY c.courseId DESC
			""", countQuery = """
			SELECT COUNT(c) FROM Course c LEFT JOIN c.teacher t
			WHERE (:q = '' OR LOWER(c.title) LIKE CONCAT('%', :q, '%')
			               OR LOWER(CONCAT(t.firstname, ' ', t.lastname)) LIKE CONCAT('%', :q, '%'))
			  AND (:status IS NULL OR c.status = :status)
			  AND (:type IS NULL OR c.type = :type)
			""")
	Page<AdminCourseSummaryDTO> searchAdminCourseSummary(@Param("q") String q, @Param("status") CourseStatus status,
			@Param("type") CourseType type, Pageable pageable);

	@Query("""
			    SELECT DISTINCT c
			    FROM Course c
			    LEFT JOIN FETCH c.modules m
			    LEFT JOIN FETCH m.lessons l
			    LEFT JOIN FETCH l.quiz
			    WHERE c.courseId = :courseId
			      AND c.status = :status
			""")
	Course findPublishedCourseForStudent(@Param("courseId") Integer courseId, @Param("status") CourseStatus status);

	@Query("""
			SELECT c.title,
			       COUNT(DISTINCT e),
			       (SELECT AVG(f.rating) FROM CourseFeedback f WHERE f.course = c),
			       COUNT(DISTINCT e) * COALESCE(c.price, 0)
			FROM Course c
			LEFT JOIN c.enrollments e
			WHERE c.teacher.teacherId = :teacherId
			GROUP BY c.courseId, c.title, c.price
			ORDER BY COUNT(DISTINCT e) DESC
			""")
			List<Object[]> findTopCoursesByEnrollment(Integer teacherId);
	@Query("""
			SELECT c.title,
			       COUNT(e),
			       COUNT(e) * COALESCE(c.price, 0)
			FROM Course c
			LEFT JOIN c.enrollments e
			WHERE c.teacher.teacherId = :teacherId
			GROUP BY c.courseId, c.title, c.price
			""")
	List<Object[]> getCourseIncomeStats(Integer teacherId);

	@Query("""
			SELECT c
			FROM Course c
			LEFT JOIN Enrollment e ON e.course.courseId = c.courseId
			WHERE c.status = 'PUBLISHED'
			GROUP BY c
			ORDER BY COUNT(e) DESC
			""")
	List<Course> findPopularCourses();

	long countByTypeAndStatus(CourseType type, CourseStatus status);

	// ===== TEACHER COUNTS =====

	long countByTeacherTeacherIdAndTypeAndStatus(Integer teacherId, CourseType type, CourseStatus status);

	@Query("SELECT c.status, COUNT(c) FROM Course c GROUP BY c.status")
	List<Object[]> countGroupedByStatus();
}
