package com.example.demo.config;

import java.time.Duration;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.example.demo.Service.FileStorageService;

@Configuration
public class WebConfig implements WebMvcConfigurer {

	private final FileStorageService storage;
	private final AuthInterceptor authInterceptor;

	public WebConfig(FileStorageService storage, AuthInterceptor authInterceptor) {
		this.storage = storage;
		this.authInterceptor = authInterceptor;
	}

	@Override
	public void addResourceHandlers(ResourceHandlerRegistry registry) {
		// Uploaded file names include a timestamp, so they never change: let the browser
		// keep them for a week (private, because some folders need a login).
		registry.addResourceHandler("/uploads/**").addResourceLocations(storage.getRoot().toUri().toString())
				.setCacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePrivate());
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(authInterceptor).addPathPatterns("/**");
	}
}
