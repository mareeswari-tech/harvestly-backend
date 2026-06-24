package com.ecommerce.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Simulates a Razorpay-style payment gateway for demo purposes.
 *
 * Real Razorpay flow:
 *   1. Backend calls Razorpay's API to create an "order", gets back an order id
 *   2. Frontend opens Razorpay's Checkout widget with that order id
 *   3. User pays; Razorpay returns payment id + signature to the frontend
 *   4. Backend verifies the signature using HMAC-SHA256 with the secret key
 *
 * This class reproduces the same shape (order id, payment id, HMAC signature)
 * without calling any external payment provider or moving real money. Swap
 * this class out for the real Razorpay SDK call without touching PaymentService's
 * public contract if you ever want to go live.
 */
@Service
public class MockPaymentGateway {

    @Value("${app.payment.mock-secret}")
    private String mockSecretKey;

    private final SecureRandom random = new SecureRandom();

    public String createMockOrder(long amountInPaise) {
        return "mock_order_" + randomHex(14);
    }

    /**
     * Simulates the user successfully completing payment on the gateway's
     * checkout page. In a real integration this step happens entirely on
     * Razorpay's servers and frontend widget - here we generate the payment id
     * and a valid signature ourselves since there's no real gateway in the loop.
     */
    public MockPaymentResult simulateSuccessfulPayment(String mockOrderId) {
        String paymentId = "mock_pay_" + randomHex(14);
        String signature = generateSignature(mockOrderId, paymentId);
        return new MockPaymentResult(mockOrderId, paymentId, signature);
    }

    /**
     * Same HMAC-SHA256(orderId + "|" + paymentId, secret) scheme Razorpay uses,
     * so PaymentService's verification logic mirrors the real integration.
     */
    public String generateSignature(String orderId, String paymentId) {
        try {
            String payload = orderId + "|" + paymentId;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(mockSecretKey.getBytes(), "HmacSHA256"));
            byte[] hash = mac.doFinal(payload.getBytes());
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new RuntimeException("Could not generate payment signature", e);
        }
    }

    public boolean verifySignature(String orderId, String paymentId, String signature) {
        String expected = generateSignature(orderId, paymentId);
        return expected.equals(signature);
    }

    private String randomHex(int length) {
        byte[] bytes = new byte[length];
        random.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes).substring(0, length);
    }

    public record MockPaymentResult(String orderId, String paymentId, String signature) {}
}
