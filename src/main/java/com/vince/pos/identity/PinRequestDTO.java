package com.vince.pos.identity;

import lombok.Data;

@Data
public class PinRequestDTO {
    private String password;   // the account password, to prove it's really them
    private String pin;
}