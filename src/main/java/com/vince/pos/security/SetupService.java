package com.vince.pos.security;

import com.vince.pos.identity.Role;
import com.vince.pos.identity.User;
import com.vince.pos.identity.UserRepository;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class SetupService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public SetupService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    // A fresh install has no users at all
    public boolean needsSetup() {
        return userRepository.count() == 0;
    }

    // synchronized so two requests arriving together can't both create an admin
    public synchronized User createFirstAdmin(String username, String password) {
        if (!needsSetup()) {
            throw new ValidationException("Setup has already been done");
        }
        if (username == null || username.trim().isEmpty()) {
            throw new ValidationException("Username cannot be empty");
        }
        if (password == null || password.length() < 8) {
            throw new ValidationException("Password must be at least 8 characters");
        }
        User admin = new User();
        admin.setUsername(username.trim());
        admin.setPassword(passwordEncoder.encode(password));
        admin.setRole(Role.ADMIN);
        return userRepository.save(admin);
    }
}