package com.vince.pos.identity;

import com.vince.pos.sales.SaleService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"local", "test"})
class ApprovalFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @MockitoBean private SaleService saleService;

    @BeforeEach
    void createAnApproverWithAPin() {
        removeTheApprover();   // a fresh one every time, so wrong-PIN counts from one test don't leak into the next
        User approver = new User();
        approver.setUsername("approver_test");
        approver.setPassword(passwordEncoder.encode("irrelevant"));
        approver.setRole("ADMIN");
        approver.setPinHash(passwordEncoder.encode("4321"));
        userRepository.save(approver);
    }

    @AfterEach
    void removeTheApprover() {
        userRepository.findByUsername("approver_test").ifPresent(userRepository::delete);
    }

    @Test
    @WithMockUser(roles = "CASHIER")
    void aCashierCanReverseASaleWithAManagersPin() throws Exception {
        mockMvc.perform(post("/api/sales/1/reverse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"test\",\"approval\":{\"username\":\"approver_test\",\"pin\":\"4321\"}}"))
                .andExpect(status().isOk());

        verify(saleService).reverseSale(1L, "test");
    }

    @Test
    @WithMockUser(roles = "CASHIER")
    void aWrongPinStopsTheReversalBeforeItHappens() throws Exception {
        mockMvc.perform(post("/api/sales/1/reverse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"test\",\"approval\":{\"username\":\"approver_test\",\"pin\":\"0000\"}}"))
                .andExpect(status().is4xxClientError());

        verifyNoInteractions(saleService);
    }
}