package com.vince.pos.identity;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/roles")
@PreAuthorize("hasAuthority('MANAGE_USERS')")
public class RoleController {

    private final RoleService roleService;

    public RoleController(RoleService roleService) {
        this.roleService = roleService;
    }

    @GetMapping
    public List<Role> getAll() {
        return roleService.getAll();
    }

    // Every permission that exists, for the tick boxes on the role screen
    @GetMapping("/permissions")
    public List<Permission> allPermissions() {
        return List.of(Permission.values());
    }

    @PostMapping
    public Role create(@RequestBody RoleRequestDTO request) {
        return roleService.create(request);
    }

    @PutMapping("/{name}")
    public Role update(@PathVariable String name, @RequestBody RoleRequestDTO request) {
        return roleService.update(name, request);
    }

    @DeleteMapping("/{name}")
    public void delete(@PathVariable String name) {
        roleService.delete(name);
    }
}