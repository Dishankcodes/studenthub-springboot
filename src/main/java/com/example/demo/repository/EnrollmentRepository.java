package com.example.demo.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.example.demo.entity.Enrollment;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Integer> {

	boolean existsByStudentStudidAndCourseCourseId(Integer studid, Integer courseId);

	@Query("""
			    SELECT e
			    FROM Enrollment e
			    WHERE e.course.teacher.teacherId = :teacherId
			    ORDER BY e.enrolledAt DESC
			""")
	List<Enrollment> findByTeacherId(Integer teacherId);

	Optional<Enrollment> findByStudentStudidAndCourseCourseId(Integer studid, Integer courseId);

	@Query("""
			SELECT COUNT(DISTINCT e.student.studid)
			FROM Enrollment e
			WHERE e.course.teacher.teacherId = :teacherId
			""")
	long countDistinctStudentsByTeacher(Integer teacherId);

	@Query("""
			SELECT COALESCE(SUM(c.price), 0)
			FROM Enrollment e
			JOIN e.course c
			WHERE c.teacher.teacherId = :teacherId
			""")
	Double getTotalRevenueByTeacher(Integer teacherId);

	@Query("""
			SELECT MONTH(e.enrolledAt), COUNT(e)
			FROM Enrollment e
			JOIN e.course c
			WHERE c.teacher.teacherId = :teacherId
			GROUP BY MONTH(e.enrolledAt)
			ORDER BY MONTH(e.enrolledAt)
			""")
	List<Object[]> countStudentsGroupedByMonth(Integer teacherId);

	List<Enrollment> findByStudentStudid(Integer studid);

	@Query("""
			SELECT e.course.courseId
			FROM Enrollment e
			WHERE e.student.studid = :studentId
			AND e.completedAt IS NOT NULL
			""")
	List<Integer> findCompletedCourses(Integer studentId);

	boolean existsByStudentStudidAndCourseTeacherTeacherId(Integer studentId, Integer refId);
	@Query("SELECT COUNT(DISTINCT e.student.studid) FROM Enrollment e")
	long countDistinctAllStudents();

	List<Enrollment> findByCourseCourseId(Integer courseId);

	long countByCourseCourseId(Integer courseId);

	@Query("""
			SELECT e.course.courseId, COUNT(e)
			FROM Enrollment e
			WHERE e.course.teacher.teacherId = :teacherId
			GROUP BY e.course.courseId
			""")
	List<Object[]> countEnrollmentsPerCourseByTeacher(Integer teacherId);

	long countByCompletedAtIsNotNull();

	@Query("SELECT COALESCE(SUM(e.course.price), 0) FROM Enrollment e WHERE e.course.type = com.example.demo.enums.CourseType.paid")
	Double totalPaidRevenue();

	List<Enrollment> findTop5ByOrderByEnrolledAtDesc();

	@Query("""
			SELECT e.course.title, COUNT(e)
			FROM Enrollment e
			GROUP BY e.course.courseId, e.course.title
			ORDER BY COUNT(e) DESC
			""")
	List<Object[]> countEnrollmentsPerCourse(org.springframework.data.domain.Pageable pageable);
}
