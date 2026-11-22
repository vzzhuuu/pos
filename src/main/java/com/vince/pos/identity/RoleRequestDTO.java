package com.vince.pos.identity;

import lombok.Data;

import java.util.Set;

@Data
public class RoleRequestDTO {
    private String name;
    private String description;
    private Set<Permission> permissions;
}