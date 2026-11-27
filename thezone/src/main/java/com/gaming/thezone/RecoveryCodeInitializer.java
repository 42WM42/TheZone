package com.gaming.thezone;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.List;

@Component
public class RecoveryCodeInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    public RecoveryCodeInitializer(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public void run(String... args) {
        List<User> users = userRepository.findAll();

        System.out.println("==========================================");
        System.out.println("       EXISTING ACCOUNT RECOVERY CODES    ");
        System.out.println("==========================================");

        for (User user : users) {
            if (user.getRecoveryCode() == null || user.getRecoveryCode().isEmpty()) {
                String code = String.valueOf(10000 + secureRandom.nextInt(90000));
                user.setRecoveryCode(code);
                userRepository.save(user);
            }
            System.out.println("Username: " + user.getUsername()
                    + " | Email: " + user.getEmail()
                    + " | Recovery Code: " + user.getRecoveryCode());
        }

        System.out.println("==========================================");
    }
}