package com.vince.pos.security;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.identity.CustomUserDetailsService;
import com.vince.pos.identity.Permission;
import com.vince.pos.identity.User;
import com.vince.pos.identity.UserRepository;
import com.vince.pos.shared.exception.ApprovalFailedException;
import com.vince.pos.shared.exception.ValidationException;
import com.vince.pos.shared.exception.ApprovalRequiredException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class ApprovalService {

    private static final int MAX_WRONG_PINS = 5;
    private static final int LOCK_MINUTES = 5;
    private static final String APPROVAL_FAILED = "Approval failed. Check the username and PIN";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final CustomUserDetailsService userDetailsService;
    private final AuditService auditService;

    public ApprovalService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                           CustomUserDetailsService userDetailsService, AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.userDetailsService = userDetailsService;
        this.auditService = auditService;
    }

    // Its own transaction: a wrong PIN must be counted even though the sale around it is rolled back
    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = ApprovalFailedException.class)
    public void authorise(Permission needed, ApprovalDTO approval) {
        Authentication current = SecurityContextHolder.getContext().getAuthentication();
        if (current != null && current.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(needed.name()))) {
            return;   // they have the permission themselves
        }

        if (approval == null || isBlank(approval.getUsername()) || isBlank(approval.getPin())) {
            throw new ApprovalRequiredException("This action needs a manager's approval");
        }

        User approver = userRepository.findByUsername(approval.getUsername().trim())
                .filter(User::isActive)
                .orElseThrow(() -> new ApprovalFailedException(APPROVAL_FAILED));

        LocalDateTime now = LocalDateTime.now();
        if (approver.getPinLockedUntil() != null && approver.getPinLockedUntil().isAfter(now)) {
            throw new ApprovalFailedException("Too many wrong PINs. Try again in a few minutes");
        }

        if (approver.getPinHash() == null
                || !passwordEncoder.matches(approval.getPin(), approver.getPinHash())) {
            recordWrongPin(approver, now);
            throw new ApprovalFailedException(APPROVAL_FAILED);
        }

        if (!userDetailsService.permissionsOf(approver.getRole()).contains(needed)) {
            throw new ApprovalFailedException("That user is not allowed to approve this");
        }

        approver.setPinFailedAttempts(0);
        approver.setPinLockedUntil(null);
        userRepository.save(approver);
        auditService.record(AuditAction.APPROVAL_GRANTED, "User", approver.getId(), "PIN approval",
                approver.getUsername() + " approved " + needed + " for "
                        + (current == null ? "unknown" : current.getName()));
    }

    // A person sets their own PIN, and must prove it with their account password
    @Transactional
    public void setPin(String username, String password, String pin) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ValidationException("Unknown user"));
        if (password == null || !passwordEncoder.matches(password, user.getPassword())) {
            throw new ValidationException("Wrong password");
        }
        if (pin == null || !pin.matches("\\d{4,6}")) {
            throw new ValidationException("PIN must be 4 to 6 digits");
        }
        user.setPinHash(passwordEncoder.encode(pin));
        user.setPinFailedAttempts(0);
        user.setPinLockedUntil(null);
        userRepository.save(user);
        auditService.record(AuditAction.USER_UPDATED, "User", user.getId(), "PIN changed", user.getUsername());
    }

    private void recordWrongPin(User approver, LocalDateTime now) {
        int attempts = approver.getPinFailedAttempts() + 1;
        if (attempts >= MAX_WRONG_PINS) {
            approver.setPinFailedAttempts(0);
            approver.setPinLockedUntil(now.plusMinutes(LOCK_MINUTES));
            auditService.record(AuditAction.APPROVAL_LOCKED, "User", approver.getId(),
                    "Too many wrong PINs", approver.getUsername() + " locked for " + LOCK_MINUTES + " minutes");
        } else {
            approver.setPinFailedAttempts(attempts);
        }
        userRepository.save(approver);
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}