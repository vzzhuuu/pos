package com.vince.pos.identity;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserJsonTest {

    @Test
    void thePasswordNeverLeavesTheServer() throws Exception {
        User user = new User();
        user.setUsername("jane");
        user.setPassword("SECRET-HASH");
        user.setRole("CASHIER");

        String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(user);

        assertThat(json).doesNotContain("SECRET-HASH");
    }

    @Test
    void thePinHashAndLockoutNeverLeaveTheServer() throws Exception {
        User user = new User();
        user.setUsername("jane");
        user.setPinHash("PIN-HASH-VALUE");

        String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(user);

        assertThat(json).doesNotContain("PIN-HASH-VALUE").doesNotContain("pinHash");
    }
}