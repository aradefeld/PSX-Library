package com.xbox.xbox;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import com.xbox.xbox.repository.GameRepository;
import com.xbox.xbox.model.Game;

@SpringBootApplication
public class XboxApplication {

	public static void main(String[] args) {
		SpringApplication.run(XboxApplication.class, args);
	}

}
