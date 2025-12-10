package com.payment.payment_service.controller;

import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.payment.payment_service.client.OrderClient;
import com.payment.payment_service.model.Order;
import com.payment.payment_service.model.PaymentRequest;
import com.payment.payment_service.response.PaymentResponse;
import com.payment.payment_service.response.VnPayIpnResponse;
import com.payment.payment_service.service.PaymentService;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private static final Logger log = LoggerFactory.getLogger(PaymentController.class);

    private final PaymentService paymentService;
    private final OrderClient orderClient;
    private final String frontendUrl;

    public PaymentController(PaymentService paymentService,
                             OrderClient orderClient,
                             @Value("${app.frontend-url:http://localhost:5500}") String frontendUrl) {
        this.paymentService = paymentService;
        this.orderClient = orderClient;
        this.frontendUrl = frontendUrl;
    }

    @PostMapping("/create")
    public ResponseEntity<PaymentResponse> createPayment(
            @RequestParam("amount") long amount,
            @RequestParam("orderId") String orderId,
            HttpServletRequest httpReq) {

        PaymentRequest request = new PaymentRequest();
        request.setAmount(amount);
        request.setOrderId(orderId);

        PaymentResponse res = paymentService.createPayment(request, httpReq);
        return ResponseEntity.ok(res);
    }

    @GetMapping("/vnpay-ipn")
    public VnPayIpnResponse vnpayIpn(HttpServletRequest request) {
        return paymentService.processIpn(collectParams(request));
    }

    @GetMapping("/vnpay-return")
    public ResponseEntity<String> vnpayReturn(HttpServletRequest request) {
        Map<String, String> params = collectParams(request);

        String responseCode = params.get("vnp_ResponseCode");
        String txnRef = params.get("vnp_TxnRef");
        String orderInfo = params.get("vnp_OrderInfo");

        String amountStr = params.get("vnp_Amount");
        long amount = (amountStr != null) ? Long.parseLong(amountStr) / 100 : 0;
        String homeUrl = frontendUrl + "/index.html";
        String htmlResponse;

        if ("00".equals(responseCode)) {
            paymentService.processIpn(params);

            try {
                // The order id travels in vnp_OrderInfo ("Thanh toan don hang 26")
                String orderIdStr = orderInfo == null ? "" : orderInfo.replaceAll("[^0-9]", "");
                if (orderIdStr.isEmpty()) {
                    orderIdStr = txnRef;
                }

                if (!orderIdStr.isEmpty()) {
                    Long orderId = Long.parseLong(orderIdStr);
                    orderClient.updateOrderStatus(orderId, "PAID");
                    log.info("Order {} marked as PAID after VNPay callback", orderId);
                } else {
                    log.warn("VNPay callback without a usable order id (txnRef={})", txnRef);
                }
            } catch (Exception ex) {
                log.error("Could not update order status after payment", ex);
            }

            htmlResponse = """
            <!DOCTYPE html>
            <html>
            <head>
                <meta charset="UTF-8">
                <title>Thanh toán thành công</title>
                <style>
                    body { font-family: Arial, sans-serif; text-align: center; padding: 50px; background: #f0f0f0; }
                    .success { background: white; padding: 40px; border-radius: 10px;
                             max-width: 500px; margin: 0 auto; box-shadow: 0 4px 12px rgba(0,0,0,0.1); }
                    .icon { font-size: 60px; color: #28a745; margin-bottom: 20px; }
                    h1 { color: #28a745; margin-bottom: 10px; }
                    .info { margin: 20px 0; text-align: left; background: #f9f9f9; padding: 15px; border-radius: 5px; }
                    p { margin: 8px 0; color: #555; }
                    button { background: #28a745; color: white; padding: 12px 30px;
                            border: none; border-radius: 5px; cursor: pointer; font-size: 16px; font-weight: bold; transition: 0.3s; }
                    button:hover { background: #218838; }
                </style>
            </head>
            <body>
                <div class="success">
                    <div class="icon">&#10004;</div>
                    <h1>Thanh toán thành công!</h1>
                    <div class="info">
                        <p><strong>Mã giao dịch:</strong> %s</p>
                        <p><strong>Số tiền:</strong> %s VNĐ</p>
                        <p><strong>Trạng thái:</strong> Đã cập nhật hệ thống</p>
                    </div>
                    <button onclick="window.location.href='%s'">
                        Về trang chủ
                    </button>
                </div>
            </body>
            </html>
            """.formatted(txnRef, String.format("%,d", amount), homeUrl);

        } else {
            String reason = "Giao dịch bị hủy hoặc lỗi";
            if ("24".equals(responseCode)) {
                reason = "Bạn đã hủy giao dịch";
            }
            if ("11".equals(responseCode)) {
                reason = "Hết hạn chờ thanh toán";
            }

            htmlResponse = """
            <!DOCTYPE html>
            <html>
            <head>
                <meta charset="UTF-8">
                <title>Thanh toán thất bại</title>
                <style>
                    body { font-family: Arial, sans-serif; text-align: center; padding: 50px; background: #f0f0f0; }
                    .failed { background: white; padding: 40px; border-radius: 10px;
                             max-width: 500px; margin: 0 auto; box-shadow: 0 4px 12px rgba(0,0,0,0.1); }
                    .icon { font-size: 60px; color: #dc3545; margin-bottom: 20px; }
                    h1 { color: #dc3545; margin-bottom: 10px; }
                    p { color: #555; }
                    .error-code { font-weight: bold; color: #dc3545; margin: 15px 0; }
                    button { background: #dc3545; color: white; padding: 12px 30px;
                           border: none; border-radius: 5px; cursor: pointer; font-size: 16px; transition: 0.3s; }
                    button:hover { background: #c82333; }
                </style>
            </head>
            <body>
                <div class="failed">
                    <div class="icon">&#10008;</div>
                    <h1>Thanh toán thất bại!</h1>
                    <p>Lý do: <strong>%s</strong></p>
                    <p class="error-code">Mã lỗi VNPAY: %s</p>
                    <br>
                    <button onclick="window.location.href='%s'">Quay về trang chủ</button>
                </div>
            </body>
            </html>
            """.formatted(reason, responseCode, homeUrl);
        }

        return ResponseEntity.ok()
                .header("Content-Type", "text/html; charset=UTF-8")
                .body(htmlResponse);
    }

    @GetMapping("/all")
    public ResponseEntity<List<Order>> getAllOrders() {
        return ResponseEntity.ok(paymentService.getAllOrders());
    }

    private Map<String, String> collectParams(HttpServletRequest request) {
        Map<String, String> params = new HashMap<>();
        Enumeration<String> names = request.getParameterNames();
        while (names.hasMoreElements()) {
            String key = names.nextElement();
            params.put(key, request.getParameter(key));
        }
        return params;
    }
}
