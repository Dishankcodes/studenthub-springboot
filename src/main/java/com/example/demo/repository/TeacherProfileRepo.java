package com.example.demo.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import com.example.demo.entity.TeacherProfile;

public interface TeacherProfileRepo extends JpaRepository<TeacherProfile, Integer> {

	TeacherProfile findByTeacherTeacherId(Integer teacherId);

	List<TeacherProfile> findByTeacherTeacherIdIn(Collection<Integer> teacherIds);

}
