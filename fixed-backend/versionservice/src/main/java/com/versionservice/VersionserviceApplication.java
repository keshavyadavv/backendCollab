package com.versionservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients
public class VersionserviceApplication {

	public static void main(String[] args) {
		SpringApplication.run(VersionserviceApplication.class, args);
	}

}
