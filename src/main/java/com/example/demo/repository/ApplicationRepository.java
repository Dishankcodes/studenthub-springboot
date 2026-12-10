package com.example.demo.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.demo.entity.InternshipApplication;
import com.example.demo.enums.ApplicationStatus;

public interface ApplicationRepository extends JpaRepository<InternshipApplication, Integer> {

	boolean existsByStudent_StudidAndInternship_Id(Integer studentId, Integer internshipId);

	List<InternshipApplication> findByInternshipId(Integer internshipId);

	List<InternshipApplication> findByStudent_Studid(Integer studentId);

	Optional<InternshipApplication> findByStudent_StudidAndInternship_Id(Integer studentId, Integer internshipId);

	List<InternshipApplication> findByInternship_IdAndStatusIn(Integer internshipId, List<ApplicationStatus> statuses);

	void deleteByStudent_Studid(Integer studentId);

	List<InternshipApplication> findTop5ByOrderByIdDesc();

	@org.springframework.data.jpa.repository.Query("""
			SELECT a.internship.title, COUNT(a)
			FROM InternshipApplication a
			GROUP BY a.internship.id, a.internship.title
			ORDER BY COUNT(a) DESC
			""")
	List<Object[]> countApplicationsPerInternship(org.springframework.data.domain.Pageable pageable);

	@org.springframework.data.jpa.repository.Query("SELECT a.status, COUNT(a) FROM InternshipApplication a GROUP BY a.status")
	List<Object[]> countGroupedByStatus();
}
