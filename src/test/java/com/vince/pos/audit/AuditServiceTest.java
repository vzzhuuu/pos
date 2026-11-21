package com.vince.pos.audit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    @Mock private AuditLogRepository auditLogRepository;
    @InjectMocks private AuditService auditService;

    @AfterEach
    void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    private AuditLog saved() {
        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void recordsWhoDidWhatAndWhy() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("jane", "x", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));

        auditService.record(AuditAction.SALE_RETURNED, "Sale", 42L, "faulty", "1x Cola");

        AuditLog log = saved();
        assertThat(log.getUsername()).isEqualTo("jane");
        assertThat(log.getAction()).isEqualTo(AuditAction.SALE_RETURNED);
        assertThat(log.getEntityType()).isEqualTo("Sale");
        assertThat(log.getEntityId()).isEqualTo(42L);
        assertThat(log.getReason()).isEqualTo("faulty");
        assertThat(log.getCreatedAt()).isNotNull();
    }

    @Test
    void usesSystemWhenNobodyIsLoggedIn() {
        auditService.record(AuditAction.SETTINGS_CHANGED, "Settings", 1L, null, null);

        assertThat(saved().getUsername()).isEqualTo("system");
    }

    @Test
    void longDetailsAreCutToFitTheColumn() {
        auditService.record(AuditAction.SALE_EDITED, "Sale", 1L, null, "x".repeat(1500));

        assertThat(saved().getDetails()).hasSize(1000);
    }
}