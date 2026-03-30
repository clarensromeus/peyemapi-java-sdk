package io.peyemapi;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Map;

/**
 * PeyemAPI client for Java.
 *
 * <h2>Quick Start</h2>
 * <pre>{@code
 * PeyemClient client = new PeyemClient("sk_user_...");
 *
 * // Create a payment
 * Map<String, Object> response = client.createPayment(
 *     new PaymentOptions(500, "ORDER-123").returnUrl("https://example.com/return")
 * );
 * String paymentUrl = (String) response.get("payment_url");
 * }</pre>
 *
 * <h2>Spring Boot</h2>
 * <pre>{@code
 * @Bean
 * public PeyemClient peyemClient(@Value("${peyem.api.key}") String key) {
 *     return new PeyemClient(key);
 * }
 * }</pre>
 */
public class PeyemClient {

    private static final String DEFAULT_API_URL =
            "https://fyxmoljbnionrylsmfoo.supabase.co/functions/v1/bazik-api";

    private final String apiUrl;
    private final String secretKey;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    // ──────────────────────────────────────────────────────────────────
    // Constructors
    // ──────────────────────────────────────────────────────────────────

    /**
     * Create a client, reading the key from the {@code PEYEM_API_KEY} environment variable.
     */
    public PeyemClient() {
        this(null, null);
    }

    /**
     * @param secretKey Your API secret key (sk_user_...)
     */
    public PeyemClient(String secretKey) {
        this(secretKey, null);
    }

    /**
     * @param secretKey Your API secret key
     * @param apiUrl    Override the API base URL (or null to use default / env var)
     */
    public PeyemClient(String secretKey, String apiUrl) {
        String key = (secretKey != null && !secretKey.isEmpty())
                ? secretKey
                : System.getenv("PEYEM_API_KEY");

        if (key == null || key.isEmpty()) {
            throw new PeyemException(
                "API Secret Key is required. Pass it to the constructor or set PEYEM_API_KEY."
            );
        }

        String url = apiUrl;
        if (url == null || url.isEmpty()) {
            String envUrl = System.getenv("PEYEM_API_URL");
            url = (envUrl != null && !envUrl.isEmpty()) ? envUrl : DEFAULT_API_URL;
        }

        this.secretKey   = key;
        this.apiUrl      = url.replaceAll("/$", "");
        this.httpClient  = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.objectMapper = new ObjectMapper();
    }

    // ──────────────────────────────────────────────────────────────────
    // Public API methods
    // ──────────────────────────────────────────────────────────────────

    /**
     * Initiate a payment.
     *
     * @param options Payment parameters built with {@link PaymentOptions}
     * @return API response map (may contain {@code payment_url})
     * @throws PeyemException on API or network error
     */
    public Map<String, Object> createPayment(PaymentOptions options) {
        String body = toJson(options.toMap());
        HttpRequest request = baseRequest("/pay")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return executeRequest(request);
    }

    /**
     * Check the status of a payment.
     *
     * @param referenceId The reference ID used when creating the payment
     * @return API response with {@code status}, {@code amount}, etc.
     */
    public Map<String, Object> checkStatus(String referenceId) {
        HttpRequest request = baseRequest("/status?referenceId=" + referenceId)
                .GET()
                .build();
        return executeRequest(request);
    }

    /**
     * Get the account balance.
     *
     * @return API response with {@code balance} and {@code currency}
     */
    public Map<String, Object> getBalance() {
        HttpRequest request = baseRequest("/balance")
                .GET()
                .build();
        return executeRequest(request);
    }

    /**
     * Verify an incoming webhook signature using HMAC-SHA256.
     *
     * @param payload       Raw request body string
     * @param signature     Value from the {@code X-Webhook-Signature} header
     * @param webhookSecret Your webhook secret (whsec_...)
     * @return {@code true} if the signature is valid
     */
    public static boolean verifyWebhookSignature(String payload, String signature, String webhookSecret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec keySpec = new SecretKeySpec(
                    webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"
            );
            mac.init(keySpec);
            byte[] hash = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));

            // Convert to hex
            StringBuilder hexBuilder = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hexBuilder.append(String.format("%02x", b));
            }
            String expected = hexBuilder.toString();

            // Constant-time comparison to prevent timing attacks
            return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8)
            );
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new PeyemException("Error computing webhook signature: " + e.getMessage(), e);
        }
    }

    // ──────────────────────────────────────────────────────────────────
    // Internals
    // ──────────────────────────────────────────────────────────────────

    private HttpRequest.Builder baseRequest(String path) {
        return HttpRequest.newBuilder()
                .uri(URI.create(apiUrl + path))
                .header("Content-Type", "application/json")
                .header("Accept",       "application/json")
                .header("Authorization","Bearer " + secretKey)
                .timeout(Duration.ofSeconds(30));
    }

    private Map<String, Object> executeRequest(HttpRequest request) {
        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException | InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PeyemException("Network error: " + e.getMessage(), e);
        }

        Map<String, Object> body;
        try {
            body = objectMapper.readValue(response.body(), new TypeReference<>() {});
        } catch (Exception e) {
            body = Map.of();
        }

        if (response.statusCode() >= 400) {
            String message = body.containsKey("message")
                    ? String.valueOf(body.get("message"))
                    : "API request failed with status " + response.statusCode();
            throw new PeyemException(message, response.statusCode());
        }

        return body;
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw new PeyemException("Failed to serialize request body: " + e.getMessage(), e);
        }
    }
}
