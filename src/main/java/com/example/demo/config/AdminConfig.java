package com.example.demo.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.example.demo.service.PasswordService;
import com.example.demo.entity.Admin;
import com.example.demo.repository.AdminRepository;

/**
 * Creates the first admin account on startup.
 *
 * The email/password come from environment variables (ADMIN_EMAIL, ADMIN_PASSWORD,
 * optional ADMIN_USERNAME) - never from the code, because this repository is public
 * and a hard-coded password would let anyone log in to the admin panel.
 * If the variables are not set, nothing is created.
 */
@Configuration
public class AdminConfig {

	private static final Logger log = LoggerFactory.getLogger(AdminConfig.class);

	@Bean
	CommandLineRunner initAdmin(AdminRepository repo, PasswordService passwords,
			@Value("${app.admin.email:}") String email, @Value("${app.admin.password:}") String password,
			@Value("${app.admin.username:Admin}") String username) {
		return args -> {
			if (email.isBlank() || password.isBlank()) {
				if (repo.count() == 0) {
					log.warn("No admin account exists. Set ADMIN_EMAIL and ADMIN_PASSWORD to create one.");
				}
				return;
			}
			if (repo.findByEmail(email).isPresent()) {
				return;
			}
			if (password.length() < 8) {
				log.warn("ADMIN_PASSWORD must be at least 8 characters; admin account not created.");
				return;
			}
			Admin admin = new Admin();
			admin.setUsername(username);
			admin.setEmail(email);
			admin.setPassword(passwords.hash(password));
			repo.save(admin);
			log.info("Default admin account created for {}", email);
		};
	}
}
