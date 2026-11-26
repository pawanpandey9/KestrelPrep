package com.kestrelprep.kestrelprep_backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.kestrelprep.kestrelprep_backend.config.DotenvLoader;

@SpringBootApplication
public class KestrelprepBackendApplication {

	public static void main(String[] args) {
		DotenvLoader.load();
		SpringApplication.run(KestrelprepBackendApplication.class, args);
	}

}
