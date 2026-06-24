package com.ecommerce.service;

import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailService {

    private final JavaMailSender mailSender;

    @Value("${app.mail.from}")
    private String fromAddress;

    @Value("${app.mail.from-name}")
    private String fromName;

    @Async
    public void sendOrderConfirmationEmail(String toEmail, String customerName, Order order) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromAddress, fromName);
            helper.setTo(toEmail);
            helper.setSubject("Your Harvestly order #" + order.getId() + " is confirmed");
            helper.setText(buildOrderEmailHtml(customerName, order), true);

            mailSender.send(message);
            log.info("Order confirmation email sent for order #{} to {}", order.getId(), toEmail);
        } catch (MessagingException e) {
            log.error("Failed to send order confirmation email for order #{}: {}", order.getId(), e.getMessage());
        } catch (Exception e) {
            log.error("Unexpected error sending order confirmation email for order #{}: {}", order.getId(), e.getMessage());
        }
    }

    private String buildOrderEmailHtml(String customerName, Order order) {
        StringBuilder itemsHtml = new StringBuilder();
        for (OrderItem item : order.getItems()) {
            itemsHtml.append("<tr>")
                    .append("<td style='padding:8px 0;'>").append(item.getProduct().getName())
                    .append(" &times; ").append(item.getQuantity()).append("</td>")
                    .append("<td style='padding:8px 0; text-align:right;'>₹")
                    .append(item.getPriceAtPurchase().multiply(BigDecimal.valueOf(item.getQuantity())))
                    .append("</td>")
                    .append("</tr>");
        }

        return "<div style='font-family:Arial,sans-serif; max-width:480px; margin:0 auto;'>"
                + "<h2 style='color:#1F3A2E;'>Thanks, " + customerName + "!</h2>"
                + "<p>Your order <strong>#" + order.getId() + "</strong> has been confirmed.</p>"
                + "<table style='width:100%; border-collapse:collapse; margin-top:16px;'>"
                + itemsHtml
                + "<tr><td style='padding-top:12px; border-top:1px solid #ddd; font-weight:bold;'>Total</td>"
                + "<td style='padding-top:12px; border-top:1px solid #ddd; font-weight:bold; text-align:right;'>₹"
                + order.getTotalAmount() + "</td></tr>"
                + "</table>"
                + "<p style='margin-top:24px; color:#6B6557; font-size:13px;'>"
                + "This is an automated email from the Harvestly demo store.</p>"
                + "</div>";
    }
}