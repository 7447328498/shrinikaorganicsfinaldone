package com.ecom.service;

import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

@Service
public class RazorpayService {

    @Value("${razorpay.key_id}")
    private String razorpayKey;

    @Value("${razorpay.secret_key}")
    private String razorpaySecret;

    private RazorpayClient razorpayClient;

    @Autowired
    private JavaMailSender mailSender;

    @PostConstruct
    public void init() throws RazorpayException {
        if (razorpayKey == null || razorpayKey.isEmpty() || razorpaySecret == null || razorpaySecret.isEmpty()) {
            throw new IllegalStateException("Razorpay keys are missing! Check application.properties");
        }
        razorpayClient = new RazorpayClient(razorpayKey, razorpaySecret);
        System.out.println("Razorpay client initialized with key: " + razorpayKey);
    }

    public String getRazorpayKey() {
        return razorpayKey;
    }

    public Map<String, Object> createOrder(int amount, String currency, String receipt) throws RazorpayException {
        JSONObject orderRequest = new JSONObject();
        orderRequest.put("amount", amount); // in paise
        orderRequest.put("currency", currency);
        orderRequest.put("receipt", receipt);
        orderRequest.put("payment_capture", 1);

        Order order = razorpayClient.orders.create(orderRequest);

        Map<String, Object> response = new HashMap<>();
        response.put("id", order.get("id"));
        response.put("amount", order.get("amount"));
        response.put("currency", order.get("currency"));
        response.put("status", order.get("status"));
        return response;
    }

    public int saveOrder(String name, String address, String contact, String pincode, String email, double amount, String paymentType) {
        System.out.println("Saving order: " + name + ", " + email + ", " + amount + ", " + paymentType);
        return (int) (Math.random() * 10000); // Mock DB order ID
    }

    public void updateOrderPayment(String paymentId, String orderId, String status) {
        System.out.println("Payment updated -> PaymentId: " + paymentId + ", OrderId: " + orderId + ", Status: " + status);
    }

    public void sendOrderEmail(int dbOrderId, String email) {
        if (email == null || email.trim().isEmpty()) return;

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(email.trim());
            message.setSubject("Shrinika Organics – Order Confirmation #" + dbOrderId);
            message.setText("Hello,\n\nThank you for shopping with Shrinika Organics!\nOrder ID: " + dbOrderId + "\n\nYour order is being processed.");

            mailSender.send(message);
            System.out.println("Confirmation email sent to: " + email);
        } catch (Exception e) {
            System.err.println("Failed to send email: " + e.getMessage());
        }
    }

    public boolean verifySignature(String paymentId, String orderId, String signature) {
        try {
            String payload = orderId + "|" + paymentId;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(razorpaySecret.getBytes(), "HmacSHA256"));
            byte[] hash = mac.doFinal(payload.getBytes());
            String generatedSignature = Base64.getEncoder().encodeToString(hash);
            return generatedSignature.equals(signature);
        } catch (Exception e) {
            System.err.println("Signature verification failed: " + e.getMessage());
            return false;
        }
    }
}
