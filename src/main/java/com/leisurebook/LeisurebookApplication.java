package com.leisurebook;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan // finds the @ConfigurationProperties records and fills them from application.yaml
public class LeisurebookApplication {

	public static void main(String[] args) {
		SpringApplication.run(LeisurebookApplication.class, args);
	}

}
