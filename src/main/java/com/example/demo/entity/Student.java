package com.example.demo.entity;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;

@Entity
@Table(name = "student")
public class Student {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Integer studid;

	@NotBlank(message = "Full Name Required")
	private String fullname;

	private String college;

	@Column(nullable = false, unique = true)
	private String email;

	private String password;

	@Column(length = 100)
	private String degree;

	@Column(length = 500)
	private String interests = "";

	@Column(updatable = false)
	private LocalDate joinedOn;

	private String profileImage; // image path

	/**
	 * FALSE until the student enters the code mailed at sign-up. NULL for accounts
	 * created before verification existed; those are treated as verified.
	 */
	private Boolean emailVerified;

	// 🔥 Enrollments
	@OneToMany(mappedBy = "student", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<Enrollment> enrollments = new ArrayList<>();

	// 🔥 Lesson Progress
	@OneToMany(mappedBy = "student", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<LessonProgress> lessonProgressList = new ArrayList<>();

	public Integer getStudid() {
		return studid;
	}

	public void setStudid(Integer studid) {
		this.studid = studid;
	}

	public List<Enrollment> getEnrollments() {
		return enrollments;
	}

	public void setEnrollments(List<Enrollment> enrollments) {
		this.enrollments = enrollments;
	}

	public List<LessonProgress> getLessonProgressList() {
		return lessonProgressList;
	}

	public void setLessonProgressList(List<LessonProgress> lessonProgressList) {
		this.lessonProgressList = lessonProgressList;
	}

	@PrePersist
	protected void onCreate() {
		this.joinedOn = LocalDate.now();
	}

	public LocalDate getJoinedOn() {
		return joinedOn;
	}

	public void setJoinedOn(LocalDate joinedOn) {
		this.joinedOn = joinedOn;
	}

	public String getProfileImage() {
		return profileImage;
	}

	public void setProfileImage(String profileImage) {
		this.profileImage = profileImage;
	}

	public String getDegree() {
		return degree;
	}

	public void setDegree(String degree) {
		this.degree = degree;
	}

	public String getInterests() {
		return interests;
	}

	public void setInterests(String interests) {
		this.interests = interests;
	}

	public String getFullname() {
		return fullname;
	}

	public void setFullname(String fullname) {
		this.fullname = fullname;
	}

	public String getCollege() {
		return college;
	}

	public void setCollege(String college) {
		this.college = college;
	}

	public String getEmail() {
		return email;
	}

	public void setEmail(String email) {
		this.email = email;
	}

	public void setPassword(String password) {
		this.password = password;
	}

	public String getPassword() {
		return password;
	}


	public Boolean getEmailVerified() {
		return emailVerified;
	}

	public void setEmailVerified(Boolean emailVerified) {
		this.emailVerified = emailVerified;
	}

	/** True unless the account still waits for its sign-up email to be confirmed. */
	public boolean isEmailConfirmed() {
		return !Boolean.FALSE.equals(emailVerified);
	}
}
