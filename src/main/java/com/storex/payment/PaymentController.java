package com.storex.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private static final Logger log = LoggerFactory.getLogger(PaymentController.class);

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    /** Vi du: GET /api/payments/pay?userId=u01&orderId=ORD-001&amount=150000 (amount > 1.000.000 se that bai) */
    @GetMapping("/pay")
    public ResponseEntity<Map<String, String>> pay(@RequestParam String userId,
                                                   @RequestParam String orderId,
                                                   @RequestParam BigDecimal amount) {
        log.info("Nhan request thanh toan tu user {}", userId);
        try {
            String transactionId = paymentService.pay(userId, orderId, amount);
            return ResponseEntity.ok(Map.of("orderId", orderId, "transactionId", transactionId, "status", "APPROVED"));
        } catch (IllegalStateException e) {
            log.warn("Tra ve loi cho user {}: {}", userId, e.getMessage());
            return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED)
                    .body(Map.of("orderId", orderId, "status", "FAILED", "error", e.getMessage()));
        }
    }
}
