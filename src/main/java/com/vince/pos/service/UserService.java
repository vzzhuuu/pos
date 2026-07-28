package com.vince.pos.service;

import com.vince.pos.exception.ValidationException;
import com.vince.pos.model.User;
import com.vince.pos.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public List<User> getAll() {
        return userRepository.findAll();
    }

    public User getById(Long id) {
        return userRepository.findById(id).orElseThrow();
    }

    public User create(User user) {
        validateUser(user);
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        return userRepository.save(user);
    }

    public User update(Long id, User updated) {
        User existing = getById(id);
        existing.setPassword(passwordEncoder.encode(updated.getPassword()));
        existing.setRole(updated.getRole());
        existing.setUsername(updated.getUsername());
        return userRepository.save(existing);
    }

    public void delete(Long id) {
        userRepository.deleteById(id);
    }

    public User login(String username, String password) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ValidationException("Invalid username or password"));

        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new ValidationException("Invalid username or password");
        }

        return user;
    }

    private void validateUser(User user) {
        if (user.getUsername() == null || user.getUsername().trim().isEmpty())
            throw new ValidationException("Username cannot be empty");
        if (user.getPassword() == null || user.getPassword().trim().isEmpty())
            throw new ValidationException("Password cannot be empty");
    }
}
