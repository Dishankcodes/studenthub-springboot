package com.example.demo.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.demo.entity.InternshipApplication;
import com.example.demo.enums.ApplicationStatus;

public interface ApplicationRepository extends JpaRepository<InternshipApplication, Integer> {

	boolean existsByStudent_StudidAndInternship_Id(Integer studentId, Integer internshipId);

	List<InternshipApplication> findByInternshipId(Integer internshipId);

	List<InternshipApplication> findByStudent_Studid(Integer studentId);

	/** Applicants of one internship, filtered by student name (lower-case) and optionally by status. */
	@Query(value = """
			SELECT a FROM InternshipApplication a JOIN a.student s
			WHERE a.internship.id = :id
			  AND (:name = '' OR LOWER(s.fullname) LIKE CONCAT('%', :name, '%'))
			  AND (:status IS NULL OR a.status = :status)
			""", countQuery = """
			SELECT COUNT(a) FROM InternshipApplication a JOIN a.student s
			WHERE a.internship.id = :id
			  AND (:name = '' OR LOWER(s.fullname) LIKE CONCAT('%', :name, '%'))
			  AND (:status IS NULL OR a.status = :status)
			""")
	Page<InternshipApplication> searchApplicants(@Param("id") Integer internshipId, @Param("name") String name,
			@Param("status") ApplicationStatus status, Pageable pageable);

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
