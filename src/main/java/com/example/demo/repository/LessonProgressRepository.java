package com.example.demo.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.demo.entity.LessonProgress;

public interface LessonProgressRepository extends JpaRepository<LessonProgress, Integer> {

	@Query("""
			    SELECT COUNT(lp)
			    FROM LessonProgress lp
			    WHERE lp.student.studid = :studentId
			    AND lp.completed = true
			    AND lp.completedAt IS NOT NULL
			    GROUP BY FUNCTION('DAYOFWEEK', lp.completedAt)
			""")
	List<Long> getWeeklyActivity(Integer studentId);

	boolean existsByStudentStudidAndLessonLessonId(Integer studentId, Integer lessonId);

	long countByStudentStudidAndLessonModuleCourseCourseIdAndCompletedTrue(Integer studentId, Integer courseId);

	@Query("""
			    select lp.lesson.lessonId
			    from LessonProgress lp
			    where lp.student.studid = :studentId
			      and lp.completed = true
			      and lp.lesson.module.course.courseId = :courseId
			""")
	List<Integer> findCompletedLessonIds(@Param("studentId") Integer studentId, @Param("courseId") Integer courseId);

	/** Completion timestamps of a student's lessons since the given moment (for the weekly activity chart). */
	@Query("""
			    SELECT lp.completedAt
			    FROM LessonProgress lp
			    WHERE lp.student.studid = :studentId
			    AND lp.completed = true
			    AND lp.completedAt >= :since
			""")
	List<java.time.LocalDateTime> findCompletionTimesSince(@Param("studentId") Integer studentId,
			@Param("since") java.time.LocalDateTime since);
}
