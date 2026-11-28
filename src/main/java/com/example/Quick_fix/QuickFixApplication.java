
package com.example.Quick_fix;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class QuickFixApplication {

	public static void main(String[] args) {
		SpringApplication app = new SpringApplication(QuickFixApplication.class);
		app.setLogStartupInfo(true);
		app.run(args);
	}
}
