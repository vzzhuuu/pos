package com.vince.pos.identity;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RoleRepository roleRepository;
    private final AuditService auditService;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       RoleRepository roleRepository, AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.roleRepository = roleRepository;
        this.auditService = auditService;
    }

    public List<User> getAll() {
        return userRepository.findAll();
    }

    public User getById(Long id) {
        return userRepository.findById(id).orElseThrow();
    }

    @Transactional
    public User create(User user) {
        validateUser(user);
        requireFreeUsername(user.getUsername(), null);
        user.setId(null);        // a client-sent id must never overwrite an existing user
        user.setActive(true);    // new accounts always start active
        user.setUsername(user.getUsername().trim());
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        User saved = userRepository.save(user);
        auditService.record(AuditAction.USER_CREATED, "User", saved.getId(), "User created",
                saved.getUsername() + " with role " + saved.getRole());
        return saved;
    }

    @Transactional
    public User update(Long id, User updated) {
        User existing = getById(id);
        if (updated.getUsername() == null || updated.getUsername().trim().isEmpty())
            throw new ValidationException("Username cannot be empty");
        requireKnownRole(updated.getRole());
        if (existing.isActive() && Role.ADMIN.equals(existing.getRole()) && !Role.ADMIN.equals(updated.getRole())
                && userRepository.countByRoleAndActive(Role.ADMIN, true) <= 1) {
            throw new ValidationException("There must always be at least one admin");
        }
        requireFreeUsername(updated.getUsername(), id);

        boolean passwordChanged = updated.getPassword() != null && !updated.getPassword().trim().isEmpty();
        if (passwordChanged) {
            requirePasswordLength(updated.getPassword());
        }

        String newUsername = updated.getUsername().trim();
        List<String> changes = new ArrayList<>();
        if (!Objects.equals(existing.getUsername(), newUsername))
            changes.add("username: " + existing.getUsername() + " -> " + newUsername);
        if (!Objects.equals(existing.getRole(), updated.getRole()))
            changes.add("role: " + existing.getRole() + " -> " + updated.getRole());
        if (passwordChanged) changes.add("password changed");

        existing.setUsername(newUsername);
        existing.setRole(updated.getRole());
        // A blank password means "leave it as it is"
        if (passwordChanged) {
            existing.setPassword(passwordEncoder.encode(updated.getPassword()));
        }
        User saved = userRepository.save(existing);

        auditService.record(AuditAction.USER_UPDATED, "User", id, "User updated",
                newUsername + " (" + String.join("; ", changes) + ")");
        return saved;
    }

    @Transactional
    public void delete(Long id) {
        User user = getById(id);

        Authentication current = SecurityContextHolder.getContext().getAuthentication();
        if (current != null && Objects.equals(current.getName(), user.getUsername())) {
            throw new ValidationException("You cannot delete your own account");
        }
        if (user.isActive() && Role.ADMIN.equals(user.getRole())
                && userRepository.countByRoleAndActive(Role.ADMIN, true) <= 1) {
            throw new ValidationException("There must always be at least one admin");
        }

        try {
            userRepository.delete(user);
        } catch (DataIntegrityViolationException e) {
            throw new ValidationException("This user has recorded sales or purchases and cannot be deleted");
        }
        auditService.record(AuditAction.USER_DELETED, "User", id, "User deleted", user.getUsername());
    }

    @Transactional
    public User setActive(Long id, boolean active) {
        User user = getById(id);
        if (user.isActive() == active) return user;   // nothing to change

        if (!active) {
            Authentication current = SecurityContextHolder.getContext().getAuthentication();
            if (current != null && Objects.equals(current.getName(), user.getUsername())) {
                throw new ValidationException("You cannot deactivate your own account");
            }
            if (Role.ADMIN.equals(user.getRole())
                    && userRepository.countByRoleAndActive(Role.ADMIN, true) <= 1) {
                throw new ValidationException("There must always be at least one admin");
            }
        }

        user.setActive(active);
        User saved = userRepository.save(user);
        auditService.record(active ? AuditAction.USER_REACTIVATED : AuditAction.USER_DEACTIVATED,
                "User", id, active ? "User reactivated" : "User deactivated", user.getUsername());
        return saved;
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

    private void requireFreeUsername(String username, Long exceptId) {
        userRepository.findByUsername(username.trim())
                .filter(other -> !Objects.equals(other.getId(), exceptId))
                .ifPresent(other -> {
                    throw new ValidationException("That username is already taken");
                });
    }
}