package com.vince.pos.identity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Id;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "users")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String username;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;

    private String role;

    // A deactivated user can't sign in, but their old sales and purchases stay linked to them
    private boolean active = true;

    private LocalDateTime createdAt = LocalDateTime.now();

    @JsonIgnore
    private String pinHash;

    @JsonIgnore
    private int pinFailedAttempts = 0;

    @JsonIgnore
    private LocalDateTime pinLockedUntil;
}
