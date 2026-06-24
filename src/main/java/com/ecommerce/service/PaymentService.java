package com.ecommerce.service;

import com.ecommerce.dto.response.PaymentInitResponse;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private final MockPaymentGateway paymentGateway;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final EmailService emailService;

    @Transactional
    public PaymentInitResponse createPaymentOrder(Long internalOrderId) {
        Order order = orderRepository.findById(internalOrderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        long amountInPaise = order.getTotalAmount().multiply(BigDecimal.valueOf(100)).longValue();

        String mockOrderId = paymentGateway.createMockOrder(amountInPaise);

        Payment payment = Payment.builder()
                .order(order)
                .razorpayOrderId(mockOrderId)
                .amount(order.getTotalAmount())
                .status(PaymentStatus.CREATED)
                .build();
        paymentRepository.save(payment);

        return PaymentInitResponse.builder()
                .razorpayOrderId(mockOrderId)
                .razorpayKeyId("mock_key_id")
                .amountInPaise(amountInPaise)
                .currency("INR")
                .orderId(order.getId())
                .build();
    }

    @Transactional
    public void verifyAndCapturePayment(String gatewayOrderId, String gatewayPaymentId, String signature) {
        Payment payment = paymentRepository.findByRazorpayOrderId(gatewayOrderId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment record not found"));

        boolean isValid = paymentGateway.verifySignature(gatewayOrderId, gatewayPaymentId, signature);

        if (!isValid) {
            payment.setStatus(PaymentStatus.FAILED);
            paymentRepository.save(payment);
            throw new IllegalStateException("Payment signature verification failed");
        }

        payment.setRazorpayPaymentId(gatewayPaymentId);
        payment.setStatus(PaymentStatus.PAID);
        paymentRepository.save(payment);

        Order order = payment.getOrder();
        order.setStatus(OrderStatus.CONFIRMED);
        orderRepository.save(order);

        order.getItems().forEach(item -> item.getProduct().getName());

        emailService.sendOrderConfirmationEmail(
                order.getUser().getEmail(), order.getUser().getName(), order);
    }

    public MockPaymentGateway.MockPaymentResult simulateCheckout(String gatewayOrderId) {
        return paymentGateway.simulateSuccessfulPayment(gatewayOrderId);
    }
}