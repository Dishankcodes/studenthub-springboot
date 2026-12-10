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
* In-app **notifications** when an application, test or certificate changes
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
src/main/java/com/example/demo/
│── controller/   (web pages and form handlers)
│── service/      (mail, files, passwords, notifications)
│── repository/   (Spring Data JPA)
│── entity/  enums/  util/  config/  security/  scheduler/
src/main/resources/
│── templates/            (Thymeleaf pages)
│   └── fragments/        (shared sidebars per role, <head> meta tags, pager)
│── static/
│   ├── css/pages/        (one stylesheet per page)
│   ├── css/  javascript/  images/
│── db/migration/         (Flyway)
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
- that every main page renders for each role (with open-in-view off, so a page that reads unloaded data fails the test),
- forgot-password, email verification, list paging and the admin audit log,
- that the Flyway baseline matches the entities.

CI (GitHub Actions) runs the same tests on every push and pull request to `master`.

### Database migrations (Flyway)

The schema is versioned in `src/main/resources/db/migration`.

- `V1__baseline_schema.sql` is the full schema. It only runs on an **empty** database. An existing database is marked as version 1 on first start and nothing in it changes.
- `V2` adds the Spring Session tables, `V3` the student notifications table.
- For a schema change, add a new file such as `V4__add_course_language.sql`. Flyway runs it once on the next start, in version order. Never edit a migration that has already run anywhere.
- Hibernate still adds missing tables and columns as a safety net (`DDL_AUTO=update`, the default). Once production has started with Flyway, set `DDL_AUTO=validate` so only migrations change the schema.

### File uploads (Cloudinary)

Uploads are stored on local disk by default (`UPLOAD_DIR`, default `./uploads`). Render's disk is wiped on every deploy, so in production set `CLOUDINARY_URL` and uploads go to Cloudinary instead:

1. Create a free account at cloudinary.com.
2. Dashboard → copy the **API environment variable**. It looks like `cloudinary://<api_key>:<api_secret>@<cloud_name>`.
3. Settings → Security → turn on **Allow delivery of PDF and ZIP files**, so lesson notes and certificates open.
4. On Render, add the environment variable `CLOUDINARY_URL` with that value. Optionally set `CLOUDINARY_FOLDER` (default `eduplatform`).

How it works:
- Links stay `/uploads/...`, so nothing in the database changes. The app checks access first (`config/AuthInterceptor`), then redirects to Cloudinary.
- Profile photos and course thumbnails are public uploads.
- Lesson videos and notes, resumes, certificates and announcement files are uploaded as *authenticated*. Cloudinary only serves them through a URL signed with your API secret.
- Videos over 20 MB are uploaded in chunks. Cloudinary's free plan caps a video at 100 MB.
- Files uploaded to local disk before the switch are not copied over. On Render they were already lost on each deploy.

### Docker

```powershell
docker build -t eduplatform .
docker run -p 8082:8082 -e DB_URL=... -e DB_USER=... -e DB_PASS=... -e MAIL_USER=... -e MAIL_PASS=... -v eduplatform-uploads:/data/uploads eduplatform
```

### Security notes

- Login and roles are enforced centrally in `config/AuthInterceptor`. Pages are matched by URL prefix: `/admin*` and `/manage-*` for admins, `/teacher*` for teachers, `/student*`, `/chat/` and `/connection/` for students.
- Passwords are hashed with BCrypt. Old plain-text passwords still work and are upgraded automatically on the next login.
- Uploads go through `service/FileStorageService`, which checks file types and cleans up file names. Private folders such as lesson videos, resumes and certificates are access-checked.
- Cross-site POSTs are blocked by `config/SameOriginFilter` and the SameSite session cookie.
- Every response carries a Content-Security-Policy and the usual hardening headers (`config/SecurityHeadersFilter`); HSTS is added behind HTTPS.
- Sessions are stored in the database (Spring Session JDBC, cookie `SESSION`), so restarts and redeploys do not sign anyone out. Set `COOKIE_SECURE=true` in production.
- Signed-in pages send `noindex`; only the public pages are open to search engines (`static/robots.txt`).
- Login and code forms are rate-limited per IP (`security/LoginRateLimiter`). New students confirm their email with a code (`EMAIL_VERIFICATION`, default on).
- Every admin change and every admin sign-in attempt is recorded in the audit log (`config/AdminAuditInterceptor`, admin page "Audit Log").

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
