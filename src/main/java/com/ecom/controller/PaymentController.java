package com.ecom.controller;

import com.ecom.model.Cart;
import com.ecom.model.UserDtls;
import com.ecom.service.CartService;
import com.ecom.service.RazorpayService;
import com.ecom.service.UserService;
import com.razorpay.RazorpayException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/payment")
public class PaymentController {

    private static final Logger logger = LoggerFactory.getLogger(PaymentController.class);

    @Autowired
    private RazorpayService razorpayService;

    @Autowired
    private CartService cartService;

    @Autowired
    private UserService userService;

    private double packagingCharge = 20.0;

    @GetMapping("/checkout")
    public String checkoutPage(Model model, Principal principal) {
        UserDtls user = userService.getUserByEmail(principal.getName());
        List<Cart> cartItems = cartService.getCartsByUser(user.getId());

        double subtotal = cartItems.stream()
                .mapToDouble(c -> (c.getProduct().getDiscountPrice() != null ?
                        c.getProduct().getDiscountPrice() :
                        c.getProduct().getPrice()) * c.getQuantity())
                .sum();
        double totalOrderPrice = subtotal + packagingCharge;

        model.addAttribute("cartItems", cartItems);
        model.addAttribute("orderPrice", subtotal);
        model.addAttribute("totalOrderPrice", totalOrderPrice);
        model.addAttribute("razorpayKey", razorpayService.getRazorpayKey());
        model.addAttribute("user", user);

        return "razorpay"; 
    }

    @PostMapping("/prepare-order")
    @ResponseBody
    public Map<String, Object> prepareOrder(@RequestBody Map<String, Object> req) throws RazorpayException {
        Map<String, Object> response = new HashMap<>();
        try {
            String name = (String) req.get("name");
            String email = (String) req.get("email");
            String address = (String) req.get("address");
            String contact = (String) req.get("contact");
            String pincode = (String) req.get("pincode");
            double amount = Double.parseDouble(req.get("amount").toString());
            int amountInPaise = (int)(amount * 100);

            Map<String, Object> razorpayOrder = razorpayService.createOrder(amountInPaise, "INR",
                    "receipt_" + System.currentTimeMillis());
            int dbOrderId = razorpayService.saveOrder(name, address, contact, pincode, email, amount, "PENDING");

            response.put("razorpayOrderId", razorpayOrder.get("id"));
            response.put("amount", razorpayOrder.get("amount"));
            response.put("currency", razorpayOrder.get("currency"));
            response.put("dbOrderId", dbOrderId);
            response.put("email", email);
            response.put("status", "success");

        } catch (Exception e) {
            logger.error("Failed to prepare Razorpay order", e);
            response.put("status", "error");
            response.put("message", "Invalid order details");
        }
        return response;
    }

    @PostMapping("/online/confirm")
    @ResponseBody
    public Map<String, Object> confirmOnlinePayment(@RequestBody Map<String, Object> data) {
        Map<String, Object> result = new HashMap<>();
        try {
            String paymentId = (String)data.get("payment_id");
            String orderId = (String)data.get("order_id");
            String signature = (String)data.get("signature");
            Integer dbOrderId = (Integer)data.get("dbOrderId");
            String email = (String)data.get("email");

            if(!razorpayService.verifySignature(paymentId, orderId, signature)) {
                result.put("status", "error");
                result.put("message", "Invalid payment signature");
                return result;
            }

            razorpayService.updateOrderPayment(paymentId, orderId, "PAID");
            if(dbOrderId != null) razorpayService.sendOrderEmail(dbOrderId, email);

            result.put("status", "success");
            result.put("dbOrderId", dbOrderId);
            result.put("paymentId", paymentId);

        } catch (Exception e) {
            logger.error("Online payment confirmation failed", e);
            result.put("status", "error");
            result.put("message", "Failed to confirm payment");
        }
        return result;
    }

    @GetMapping("/success")
    public String paymentSuccess(@RequestParam(required = false) String paymentId,
                                 @RequestParam(required = false) Integer dbOrderId,
                                 Model model) {
        model.addAttribute("paymentId", paymentId);
        model.addAttribute("dbOrderId", dbOrderId);
        return "payment_success";
    }
}
