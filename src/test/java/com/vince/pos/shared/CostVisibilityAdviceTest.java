package com.vince.pos.shared;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJacksonValue;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

class CostVisibilityAdviceTest {

    private final CostVisibilityAdvice advice = new CostVisibilityAdvice();

    @AfterEach
    void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    private Class<?> viewSeenBy(String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("someone", "x", AuthorityUtils.createAuthorityList(authorities)));
        return viewChosen();
    }

    private Class<?> viewChosen() {
        MappingJacksonValue body = new MappingJacksonValue(new Object());
        advice.beforeBodyWriteInternal(body, MediaType.APPLICATION_JSON, null, null, null);
        return body.getSerializationView();
    }

    @Test
    void aUserWithViewCostSeesCostFields() {
        assertThat(viewSeenBy("ROLE_SENIOR_CASHIER", "VIEW_COST")).isEqualTo(Views.Admin.class);
    }

    @Test
    void aUserWithoutViewCostDoesNot() {
        assertThat(viewSeenBy("ROLE_CASHIER", "SALE_RETURN")).isEqualTo(Views.Public.class);
    }

    @Test
    void theAdminRoleNameAloneIsNoLongerEnough() {
        // admins get VIEW_COST through their permission list; the role name is not what counts
        assertThat(viewSeenBy("ROLE_ADMIN")).isEqualTo(Views.Public.class);
    }

    @Test
    void nobodyLoggedInSeesNoCost() {
        SecurityContextHolder.clearContext();
        assertThat(viewChosen()).isEqualTo(Views.Public.class);
    }
}