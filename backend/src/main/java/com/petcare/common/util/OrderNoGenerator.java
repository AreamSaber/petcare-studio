package com.petcare.common.util;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicInteger;

public final class OrderNoGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter ORDER_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final AtomicInteger SEQUENCE = new AtomicInteger(RANDOM.nextInt(100));

    private OrderNoGenerator() {
    }

    /**
     * Generates a unique order number with format: PC + yyyyMMddHHmmss + 4 random digits + 2 sequence digits (22 chars <= 32).
     */
    public static String nextOrderNo() {
        String timestamp = LocalDateTime.now().format(ORDER_TIME_FORMATTER);
        int randomDigits = RANDOM.nextInt(10_000);
        int seqDigits = Math.floorMod(SEQUENCE.getAndIncrement(), 100);
        return String.format("PC%s%04d%02d", timestamp, randomDigits, seqDigits);
    }

    /**
     * Generates a 6-digit numeric check-in verification code (100000..999999).
     */
    public static String nextVerifyCode() {
        int code = 100_000 + RANDOM.nextInt(900_000);
        return String.format("%06d", code);
    }
}
