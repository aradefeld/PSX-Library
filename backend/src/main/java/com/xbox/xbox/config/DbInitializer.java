package com.xbox.xbox.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class DbInitializer implements CommandLineRunner {

    private final JdbcTemplate jdbcTemplate;

    public DbInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(String... args) throws Exception {
        System.out.println("Running database schema fix...");
        try {
            jdbcTemplate.execute("ALTER TABLE games ALTER COLUMN xbox_title_id DROP NOT NULL;");
            System.out.println("Successfully removed NOT NULL constraint from xbox_title_id.");
        } catch (Exception e) {
            System.err.println("Database fix already applied or failed: " + e.getMessage());
        }
    }
}
