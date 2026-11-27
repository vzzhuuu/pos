package com.vince.pos.identity;

import java.util.List;

public record MeDTO(String username, String role, List<String> permissions) {
}