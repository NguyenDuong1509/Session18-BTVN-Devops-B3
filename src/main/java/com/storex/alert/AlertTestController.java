package com.storex.alert;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;

/** API dung de test canh bao ERROR len Discord/Slack. */
@RestController
@RequestMapping("/api/test")
public class AlertTestController {

    private static final Logger log = LoggerFactory.getLogger(AlertTestController.class);

    /** log.error don gian, khong co exception. */
    @GetMapping("/db-error")
    public String dbError() {
        log.error("Lỗi DB");
        return "Da ghi log.error(\"Lỗi DB\")";
    }

    /** log.error kem Exception => stack trace duoc gui kem trong tin nhan. */
    @GetMapping("/db-exception")
    public String dbException() {
        try {
            throw new SQLException("Connection refused: khong ket noi duoc MySQL tai db:3306");
        } catch (SQLException e) {
            log.error("Lỗi DB khi luu don hang", e);
        }
        return "Da ghi log.error kem exception";
    }

    /** Log WARN: KHONG duoc ban len Discord. */
    @GetMapping("/warn")
    public String warn() {
        log.warn("Canh bao nhe: cache sap day");
        return "Da ghi log.warn";
    }
}
