package com.gaming.thezone;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;
import java.util.Collections;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        if ("19073@acs.sch.ae".equalsIgnoreCase(user.getEmail()) && !"ROLE_ADMIN".equals(user.getRole())) {
            user.setRole("ROLE_ADMIN");
            userRepository.save(user);
        }

        String role = user.getRole() != null ? user.getRole() : "ROLE_USER";

        return org.springframework.security.core.userdetails.User.builder()
            .username(user.getEmail())
            .password(user.getPassword())
            .authorities(Collections.singletonList(new SimpleGrantedAuthority(role)))
            .accountLocked(user.isBanned())
            .build();
    }
}