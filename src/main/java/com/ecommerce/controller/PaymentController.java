package com.ecommerce.controller;

import com.ecommerce.dto.request.VerifyPaymentRequest;
import com.ecommerce.dto.response.PaymentInitResponse;
import com.ecommerce.service.MockPaymentGateway;
import com.ecommerce.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/create/{orderId}")
    public ResponseEntity<PaymentInitResponse> createPayment(@PathVariable Long orderId) {
        return ResponseEntity.ok(paymentService.createPaymentOrder(orderId));
    }

    /**
     * Demo-only endpoint standing in for Razorpay's Checkout widget. In a real
     * integration, the frontend would never call something like this - the
     * payment provider's own hosted widget collects card details and returns
     * the payment id + signature directly to the browser. Here, since there's
     * no real gateway, the frontend calls this to get a "completed payment"
     * it can then send to /verify, exactly like it would with the real widget's
     * callback payload.
     */
    @PostMapping("/simulate-checkout/{gatewayOrderId}")
    public ResponseEntity<MockPaymentGateway.MockPaymentResult> simulateCheckout(
            @PathVariable String gatewayOrderId) {
        return ResponseEntity.ok(paymentService.simulateCheckout(gatewayOrderId));
    }

    @PostMapping("/verify")
    public ResponseEntity<Map<String, String>> verifyPayment(@Valid @RequestBody VerifyPaymentRequest request) {
        paymentService.verifyAndCapturePayment(
                request.getRazorpayOrderId(),
                request.getRazorpayPaymentId(),
                request.getRazorpaySignature()
        );
        return ResponseEntity.ok(Map.of("status", "success", "message", "Payment verified and order confirmed"));
    }
}
