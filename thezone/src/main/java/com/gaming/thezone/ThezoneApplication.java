package com.gaming.thezone;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootApplication
public class ThezoneApplication {

    public static void main(String[] args) {
        SpringApplication.run(ThezoneApplication.class, args);
    }

    @Bean
    public CommandLineRunner upgradeImageColumnsAndAdmin(JdbcTemplate jdbcTemplate) {
        return args -> {
            String[] sqlCommands = {
                "ALTER TABLE post ALTER COLUMN image_url TYPE TEXT",
                "ALTER TABLE posts ALTER COLUMN image_url TYPE TEXT",
                "ALTER TABLE post ALTER COLUMN author_profile_picture_url TYPE TEXT",
                "ALTER TABLE posts ALTER COLUMN author_profile_picture_url TYPE TEXT",
                "ALTER TABLE users ALTER COLUMN profile_picture_url TYPE TEXT",
                "ALTER TABLE comment ALTER COLUMN author_profile_picture_url TYPE TEXT",
                "ALTER TABLE comments ALTER COLUMN author_profile_picture_url TYPE TEXT",
                "UPDATE users SET role = 'ROLE_ADMIN' WHERE LOWER(email) = '19073@acs.sch.ae'"
            };
            for (String sql : sqlCommands) {
                try {
                    jdbcTemplate.execute(sql);
                } catch (Exception ignored) {
                }
            }
        };
    }
}