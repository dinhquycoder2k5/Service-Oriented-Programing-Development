package com.payment.payment_service.config;

import java.nio.charset.StandardCharsets;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import jakarta.servlet.http.HttpServletRequest;

/**
 * VNPay gateway settings.
 *
 * <p>Merchant credentials are read from environment variables so that they are
 * never stored in the repository. See {@code .env.example} at the project root
 * for the expected variables.</p>
 */
public final class VNPAYConfig {

    /** Terminal ID issued by VNPay (sandbox or production). */
    public static final String vnp_TmnCode = env("VNPAY_TMN_CODE");

    /** Secret used to sign requests. Must match the terminal above. */
    public static final String vnp_HashSecret = env("VNPAY_HASH_SECRET");

    public static final String vnp_Url = envOrDefault(
            "VNPAY_URL", "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html");

    public static final String vnp_ReturnUrl = envOrDefault(
            "VNPAY_RETURN_URL", "http://localhost:8080/api/v1/payments/vnpay-return");

    private VNPAYConfig() {
    }

    /** True when both merchant credentials are present. */
    public static boolean isConfigured() {
        return !vnp_TmnCode.isBlank() && !vnp_HashSecret.isBlank();
    }

    /**
     * Creates an HmacSHA512 signature and returns it as lowercase hex.
     *
     * @param key  secret key
     * @param data data to sign
     * @return the signature, or an empty string when signing fails
     */
    public static String hmacSHA512(final String key, final String data) {
        try {
            if (key == null || data == null) {
                throw new IllegalArgumentException("key and data are required");
            }

            Mac hmac512 = Mac.getInstance("HmacSHA512");
            SecretKeySpec secretKey = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA512");
            hmac512.init(secretKey);

            byte[] result = hmac512.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(2 * result.length);
            for (byte b : result) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception ex) {
            return "";
        }
    }

    /** Returns the client IP address, honouring the usual proxy headers. */
    public static String getIpAddress(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (isUnknown(ip)) {
            ip = request.getHeader("Proxy-Client-IP");
        }
        if (isUnknown(ip)) {
            ip = request.getHeader("WL-Proxy-Client-IP");
        }
        if (isUnknown(ip)) {
            ip = request.getRemoteAddr();
        }
        return ip;
    }

    private static boolean isUnknown(String ip) {
        return ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip);
    }

    private static String env(String name) {
        String value = System.getenv(name);
        return value == null ? "" : value.trim();
    }

    private static String envOrDefault(String name, String fallback) {
        String value = env(name);
        return value.isEmpty() ? fallback : value;
    }
}
