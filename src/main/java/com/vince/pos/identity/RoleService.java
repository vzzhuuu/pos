package com.vince.pos.identity;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class RoleService {

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public RoleService(RoleRepository roleRepository, UserRepository userRepository, AuditService auditService) {
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    public List<Role> getAll() {
        return roleRepository.findAll(Sort.by("name"));
    }

    @Transactional
    public Role create(RoleRequestDTO request) {
        String name = normalizeName(request.getName());
        if (roleRepository.existsById(name)) {
            throw new ValidationException("That role already exists");
        }
        Role role = new Role();
        role.setName(name);
        role.setDescription(request.getDescription());
        role.setPermissions(permissionsOf(request));
        Role saved = roleRepository.save(role);
        auditService.record(AuditAction.ROLE_CHANGED, "Role", null, "Role created",
                name + " -> " + saved.getPermissions());
        return saved;
    }

    @Transactional
    public Role update(String name, RoleRequestDTO request) {
        if (Role.ADMIN.equals(name)) {
            throw new ValidationException("The admin role always has every permission and cannot be edited");
        }
        Role role = roleRepository.findById(name)
                .orElseThrow(() -> new ValidationException("Unknown role"));
        role.setDescription(request.getDescription());
        role.getPermissions().clear();
        role.getPermissions().addAll(permissionsOf(request));
        Role saved = roleRepository.save(role);
        auditService.record(AuditAction.ROLE_CHANGED, "Role", null, "Role updated",
                name + " -> " + saved.getPermissions());
        return saved;
    }

    @Transactional
    public void delete(String name) {
        if (Role.ADMIN.equals(name)) {
            throw new ValidationException("The admin role cannot be deleted");
        }
        Role role = roleRepository.findById(name)
                .orElseThrow(() -> new ValidationException("Unknown role"));
        if (userRepository.existsByRole(name)) {
            throw new ValidationException("Some users still have this role. Move them to another role first");
        }
        roleRepository.delete(role);
        auditService.record(AuditAction.ROLE_CHANGED, "Role", null, "Role deleted", name);
    }

    private String normalizeName(String raw) {
        String name = raw == null ? "" : raw.trim().replaceAll("\\s+", "_").toUpperCase();
        if (!name.matches("[A-Z][A-Z0-9_]{1,29}")) {
            throw new ValidationException("Role name must be 2 to 30 letters, numbers or spaces, starting with a letter");
        }
        return name;
    }

    private Set<Permission> permissionsOf(RoleRequestDTO request) {
        return request.getPermissions() == null ? new HashSet<>() : new HashSet<>(request.getPermissions());
    }
}