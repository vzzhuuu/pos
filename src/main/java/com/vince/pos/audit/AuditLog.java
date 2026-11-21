package com.vince.pos.audit;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Table(name = "audit_logs")
@Data
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String username;

    @Enumerated(EnumType.STRING)
    private AuditAction action;

    private String entityType;
    private Long entityId;

    @Column(length = 255)
    private String reason;

    @Column(length = 1000)
    private String details;

    private LocalDateTime createdAt;
}