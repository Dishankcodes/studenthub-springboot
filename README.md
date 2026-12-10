# 🎓 EduPlatform – Full Stack Learning & Internship System

EduPlatform is a **full-stack web application** inspired by platforms like Coursera, designed to provide an interactive learning experience for **students, teachers, and admins**.

It supports course creation, enrollment, certifications, internships, chat system, and much more — all in one platform.

---

## 🚀 Features

### 👨‍🎓 Student Features

* Register/Login
* Explore & enroll in courses
* Personalized **dashboard**
* View enrolled courses & progress
* Download **certificates**
* Give Instructor * Course **Feedback** 
* Apply for **internships**
* Get Certificate For **Course** & **Internship**
* Chat with teachers (WhatsApp-style system)
* Chat with admin (Support-style system)
* Search & connect with users
* Profile management (edit, password, email)
* Course recommendations

---

### 👨‍🏫 Teacher Features

* Register/Login with **OTP VERIFICATION**
* Create & publish courses
* Upload course content & materials
* **Edit** course content & materials
* Manage enrolled students
* Upload notes & resources
* Interact with students via chat
* View Feedback
* Profile management

---

### 🛠️ Admin Features

* Approve & manage courses
* Manage users (students & teachers)
* Control internships
* Design & manage **certificates**
* Monitor platform activity
* Dashboard with analytics

---

## 💡 Core Modules

* 📚 Course Management System
* 🎓 Certificate Generation System
* 💬 Real-time Chat System
* 🔐 OTP-based Authentication
* 🔎 Search & Filter System
* 🤝 Connection System (Networking)
* 📂 Notes Sharing Module
* 💼 Internship Management System
* 📊 Dashboard (Admin / Teacher / Student)

---

## 🧑‍💻 Tech Stack

### 🔹 Backend

* Java
* Spring Boot
* Spring MVC
* Spring Data JPA (Hibernate)

### 🔹 Frontend

* HTML5
* CSS3 (Custom UI + Glassmorphism)
* JavaScript
* Thymeleaf

### 🔹 Database

* MySQL

---

## 🎨 UI Highlights

* Modern **dashboard layout (sidebar + topbar)**
* Fully responsive design 📱
* Dark gradient theme with glassmorphism
* Interactive components & animations

---

## 📂 Project Structure

```
EduPlatform/
│── controllers/
│── repository/
│── entity/
│── templates/ (Thymeleaf)
│── static/
│   ├── css/
│   ├── js/
│   └── images/
│── application.properties
```

---

## 🔐 Authentication

* Email + Password login
* OTP-based verification system
* Role-based access:

  * Student
  * Teacher
  * Admin

---

## 📸 Screens

* Dashboard UI
* Course Page
* Profile Page
* Chat System
* Internship Module

---

## 🧠 Future Enhancements

* Live video classes 🎥
* AI-based recommendations 🤖
* Payment integration 💳
* Mobile app version 📱

---

## ⚙️ Setup & Development

### Run locally

1. Install Java 21+ and MySQL, and create a database `eduplatform`.
2. Set the environment variables (see `.env.example`). Never put real passwords in `application.properties`.

   ```powershell
   $env:DB_URL="jdbc:mysql://localhost:3306/eduplatform"
   $env:DB_USER="root"
   $env:DB_PASS="your-db-password"
   $env:MAIL_USER="your-gmail@gmail.com"
   $env:MAIL_PASS="your-gmail-app-password"
   $env:ADMIN_EMAIL="you@example.com"      # first admin account
   $env:ADMIN_PASSWORD="a-strong-password" # min 8 characters
   ```

   Or copy `.env.example` to `.env` in the project root and fill it in; the app reads it automatically (it is git-ignored).

   The first admin account is created on startup only when `ADMIN_EMAIL` and `ADMIN_PASSWORD` are set and no admin with that email exists yet.

3. Start the app (or run `EduPlatformApplication` from Eclipse/IntelliJ): `./mvnw spring-boot:run` and open http://localhost:8082

### Tests

`./mvnw test` runs against an in-memory H2 database, so no MySQL is needed. The tests cover:

- that the app starts and the schema builds,
- access control,
- password hashing,
- upload safety,
- that every main page renders for each role.

### Docker

```powershell
docker build -t eduplatform .
docker run -p 8082:8082 -e DB_URL=... -e DB_USER=... -e DB_PASS=... -e MAIL_USER=... -e MAIL_PASS=... -v eduplatform-uploads:/data/uploads eduplatform
```

### Security notes

- Login and roles are enforced centrally in `config/AuthInterceptor`. Pages are matched by URL prefix: `/admin*` and `/manage-*` for admins, `/teacher*` for teachers, `/student*`, `/chat/` and `/connection/` for students.
- Passwords are hashed with BCrypt. Old plain-text passwords still work and are upgraded automatically on the next login.
- Uploads go through `Service/FileStorageService`, which checks file types and cleans up file names. Private folders such as lesson videos, resumes and certificates are access-checked.
- Cross-site POSTs are blocked by `config/SameOriginFilter` and the SameSite session cookie.

---

## 🤝 Contribution

Contributions are welcome!
Feel free to fork the repo and submit a pull request.

---

## 📄 License

This project is licensed under the MIT License.

---

## 👨‍💻 Developer

**Dishank Prajapati**
BCA Student | Full Stack Developer

---

## ⭐ Support

If you like this project, please ⭐ the repository!

---
