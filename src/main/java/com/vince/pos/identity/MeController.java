package com.vince.pos.identity;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Who is logged in and what they may do, for the frontend to show or hide things.
// The backend still enforces every rule itself.
@RestController
@RequestMapping("/api/me")
public class MeController {

    @GetMapping
    public MeDTO me(Authentication authentication) {
        List<String> authorities = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
        String role = authorities.stream()
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring("ROLE_".length()))
                .findFirst()
                .orElse("");
        List<String> permissions = authorities.stream()
                .filter(a -> !a.startsWith("ROLE_"))
                .sorted()
                .toList();
        return new MeDTO(authentication.getName(), role, permissions);
    }
}