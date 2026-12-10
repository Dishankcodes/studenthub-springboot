package com.example.demo.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * @EnableAsync lets notification emails (EmailService @Async methods) be sent
 * in the background so the admin's page responds immediately.
 */
@Configuration
@EnableScheduling
@EnableAsync
public class SchedulerConfig {
}
