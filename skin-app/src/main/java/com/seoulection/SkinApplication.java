package com.seoulection;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SkinApplication {

	public static void main(String[] args) {
		SpringApplication.run(SkinApplication.class, args);
	}

}
