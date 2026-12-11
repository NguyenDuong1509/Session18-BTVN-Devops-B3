package com.storex.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    public String pay(String userId, String orderId, BigDecimal amount) {
        log.info("User {} bat dau thanh toan don hang {}, so tien {}", userId, orderId, amount);

        log.info("Kiem tra so du tai khoan cua user {}", userId);
        sleep(50);

        if (amount.compareTo(new BigDecimal("1000000")) > 0) {
            log.error("Transaction Failed: so du khong du cho don hang {}", orderId);
            throw new IllegalStateException("Transaction Failed");
        }

        String transactionId = UUID.randomUUID().toString();
        log.info("Gui request toi cong thanh toan, transactionId={}", transactionId);
        sleep(50);

        log.info("Thanh toan thanh cong don hang {}", orderId);
        return transactionId;
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
