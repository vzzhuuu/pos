package com.vince.pos.security;

import lombok.Data;

@Data
public class SetupRequestDTO {
    private String username;
    private String password;
}