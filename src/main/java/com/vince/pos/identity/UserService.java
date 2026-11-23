package com.vince.pos.identity;

import com.vince.pos.shared.exception.ValidationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RoleRepository roleRepository;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder, RoleRepository roleRepository) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.roleRepository = roleRepository;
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
        if (updated.getUsername() == null || updated.getUsername().trim().isEmpty())
            throw new ValidationException("Username cannot be empty");
        requireKnownRole(updated.getRole());

        // A blank password means "leave it as it is"
        if (updated.getPassword() != null && !updated.getPassword().trim().isEmpty()) {
            requirePasswordLength(updated.getPassword());
            existing.setPassword(passwordEncoder.encode(updated.getPassword()));
        }

        existing.setUsername(updated.getUsername().trim());
        existing.setRole(updated.getRole());
        return userRepository.save(existing);
    }

    public void delete(Long id) {
        userRepository.deleteById(id);
    }

    private void validateUser(User user) {
        if (user.getUsername() == null || user.getUsername().trim().isEmpty())
            throw new ValidationException("Username cannot be empty");
        if (user.getPassword() == null || user.getPassword().trim().isEmpty())
            throw new ValidationException("Password cannot be empty");
        requirePasswordLength(user.getPassword());
        requireKnownRole(user.getRole());
    }

    private void requireKnownRole(String role) {
        if (role == null || !roleRepository.existsById(role))
            throw new ValidationException("Unknown role");
    }

    private void requirePasswordLength(String password) {
        if (password.length() < 8)
            throw new ValidationException("Password must be at least 8 characters");
    }
}
