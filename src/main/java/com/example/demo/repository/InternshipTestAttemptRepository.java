package com.example.demo.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.demo.entity.InternshipTestAttempt;

public interface InternshipTestAttemptRepository extends JpaRepository<InternshipTestAttempt, Integer> {

	InternshipTestAttempt findByStudentStudidAndInternshipId(Integer studentId, Integer internshipId);

	List<InternshipTestAttempt> findByInternship_Id(Integer internshipId);

	// removes the attempts' answers too (cascade on InternshipTestAttempt.answers)
	void deleteByStudent_Studid(Integer studentId);
}
