package com.vince.pos.identity;

import com.vince.pos.security.ApprovalDTO;
import com.vince.pos.security.ApprovalService;
import com.vince.pos.shared.exception.ApprovalFailedException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles({"local", "test"})
class PinLockoutSurvivesRollbackTest {

    @Autowired private ApprovalService approvalService;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private String givenAManagerWithPin1234() {
        User user = new User();
        user.setUsername("mgr-" + UUID.randomUUID().toString().substring(0, 8));
        user.setPassword(passwordEncoder.encode("irrelevant-Pass1"));
        user.setRole("CASHIER");
        user.setPinHash(passwordEncoder.encode("1234"));
        userRepository.save(user);
        return user.getUsername();
    }

    // Mimics a sale: the PIN check happens inside a bigger transaction that is then thrown away
    private void wrongPinInsideATransactionThatRollsBack(String username) {
        transactionTemplate.execute(status -> {
            ApprovalDTO approval = new ApprovalDTO();
            approval.setUsername(username);
            approval.setPin("0000");
            try {
                approvalService.authorise(Permission.OVERRIDE_NEGATIVE_STOCK, approval);
            } catch (ApprovalFailedException expected) {
                // the sale fails, so its transaction rolls back
            }
            status.setRollbackOnly();
            return null;
        });
    }

    @Test
    void aWrongPinIsStillCountedWhenTheSaleAroundItRollsBack() {
        String username = givenAManagerWithPin1234();

        wrongPinInsideATransactionThatRollsBack(username);

        assertThat(userRepository.findByUsername(username).orElseThrow().getPinFailedAttempts()).isEqualTo(1);
    }

    @Test
    void fiveWrongPinsLockTheApproverEvenThoughEverySaleRolledBack() {
        String username = givenAManagerWithPin1234();

        for (int i = 0; i < 5; i++) {
            wrongPinInsideATransactionThatRollsBack(username);
        }

        assertThat(userRepository.findByUsername(username).orElseThrow().getPinLockedUntil()).isNotNull();
    }
}