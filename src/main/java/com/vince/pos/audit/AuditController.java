package com.vince.pos.audit;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/audit")
@PreAuthorize("hasAuthority('VIEW_AUDIT_LOG')")
public class AuditController {

    private final AuditLogRepository auditLogRepository;

    public AuditController(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @GetMapping
    public List<AuditLog> recent(@RequestParam(required = false) String entityType,
                                 @RequestParam(required = false) Long entityId) {
        if (entityType != null && entityId != null) {
            return auditLogRepository.findTop100ByEntityTypeAndEntityIdOrderByIdDesc(entityType, entityId);
        }
        return auditLogRepository.findTop100ByOrderByIdDesc();
    }
}