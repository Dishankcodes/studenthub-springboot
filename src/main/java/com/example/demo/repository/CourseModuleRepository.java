package com.example.demo.repository;


import org.springframework.data.jpa.repository.JpaRepository;
import com.example.demo.entity.CourseModule;

public interface CourseModuleRepository extends JpaRepository<CourseModule, Integer> {

	Long countByCourseCourseId(Integer id);

}
