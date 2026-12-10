# EduPlatform

Spring Boot 4 (Java 21) + Thymeleaf + MySQL learning platform with three portals: students, teachers and admins.

## Run locally

1. Install Java 21+ and MySQL, and create a database `eduplatform`.
2. Set the environment variables (see `.env.example`). Never put real passwords in `application.properties`.

   ```powershell
   $env:DB_URL="jdbc:mysql://localhost:3306/eduplatform"
   $env:DB_USER="root"
   $env:DB_PASS="your-db-password"
   $env:MAIL_USER="your-gmail@gmail.com"
   $env:MAIL_PASS="your-gmail-app-password"
   ```

3. Start the app: `./mvnw spring-boot:run` and open http://localhost:8082

## Tests

`./mvnw test` runs against an in-memory H2 database, so no MySQL is needed. The tests cover:

- that the app starts and the schema builds,
- access control,
- password hashing,
- upload safety,
- that every main page renders for each role.

## Docker

```powershell
docker build -t eduplatform .
docker run -p 8082:8082 -e DB_URL=... -e DB_USER=... -e DB_PASS=... -e MAIL_USER=... -e MAIL_PASS=... -v eduplatform-uploads:/data/uploads eduplatform
```

## Security notes

- Login and roles are enforced centrally in `config/AuthInterceptor`. Pages are matched by URL prefix: `/admin*` and `/manage-*` for admins, `/teacher*` for teachers, `/student*`, `/chat/` and `/connection/` for students.
- Passwords are hashed with BCrypt. Old plain-text passwords still work and are upgraded automatically on the next login.
- Uploads go through `Service/FileStorageService`, which checks file types and cleans up file names. Private folders such as lesson videos, resumes and certificates are access-checked.
- Cross-site POSTs are blocked by `config/SameOriginFilter` and the SameSite session cookie.
