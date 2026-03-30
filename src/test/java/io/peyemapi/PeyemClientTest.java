package io.peyemapi;

import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PeyemClientTest {

    private MockWebServer server;
    private PeyemClient client;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        client = new PeyemClient("test_secret_key", server.url("/").toString());
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    // ── createPayment ───────────────────────────────────────────────────

    @Test
    @DisplayName("createPayment sends POST to /pay with correct auth header")
    void createPayment_success() throws Exception {
        server.enqueue(new MockResponse()
                .setBody(mapper.writeValueAsString(Map.of("payment_url", "https://moncash.com/pay/abc")))
                .addHeader("Content-Type", "application/json"));

        Map<String, Object> result = client.createPayment(
                new PaymentOptions(500, "ORDER-123").returnUrl("https://example.com")
        );

        assertEquals("https://moncash.com/pay/abc", result.get("payment_url"));

        RecordedRequest req = server.takeRequest();
        assertEquals("POST", req.getMethod());
        assertTrue(req.getPath().contains("/pay"));
        assertEquals("Bearer test_secret_key", req.getHeader("Authorization"));
        assertTrue(req.getBody().readUtf8().contains("ORDER-123"));
    }

    @Test
    @DisplayName("createPayment throws PeyemException on API error")
    void createPayment_throwsOnError() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(400)
                .setBody(mapper.writeValueAsString(Map.of("message", "Invalid amount")))
                .addHeader("Content-Type", "application/json"));

        PeyemException ex = assertThrows(PeyemException.class,
                () -> client.createPayment(new PaymentOptions(-1, "REF")));

        assertEquals("Invalid amount", ex.getMessage());
        assertEquals(400, ex.getStatusCode());
    }

    // ── checkStatus ─────────────────────────────────────────────────────

    @Test
    @DisplayName("checkStatus sends GET to /status with referenceId")
    void checkStatus_success() throws Exception {
        server.enqueue(new MockResponse()
                .setBody(mapper.writeValueAsString(Map.of("status", "completed", "amount", 500)))
                .addHeader("Content-Type", "application/json"));

        Map<String, Object> result = client.checkStatus("ORDER-123");

        assertEquals("completed", result.get("status"));

        RecordedRequest req = server.takeRequest();
        assertEquals("GET", req.getMethod());
        assertTrue(req.getPath().contains("referenceId=ORDER-123"));
    }

    // ── getBalance ──────────────────────────────────────────────────────

    @Test
    @DisplayName("getBalance sends GET to /balance")
    void getBalance_success() throws Exception {
        server.enqueue(new MockResponse()
                .setBody(mapper.writeValueAsString(Map.of("balance", 12500, "currency", "HTG")))
                .addHeader("Content-Type", "application/json"));

        Map<String, Object> result = client.getBalance();

        assertEquals(12500, result.get("balance"));
        assertEquals("HTG", result.get("currency"));

        RecordedRequest req = server.takeRequest();
        assertEquals("GET", req.getMethod());
        assertTrue(req.getPath().contains("/balance"));
    }

    // ── verifyWebhookSignature ──────────────────────────────────────────

    @Test
    @DisplayName("verifyWebhookSignature returns true for valid signature")
    void verifyWebhook_valid() {
        String payload = "{\"event\":\"payment.completed\"}";
        String secret  = "whsec_test";
        // Compute expected HMAC locally
        javax.crypto.Mac mac;
        try {
            mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(
                    secret.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256"
            ));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        byte[] hash = mac.doFinal(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : hash) sb.append(String.format("%02x", b));
        String signature = sb.toString();

        assertTrue(PeyemClient.verifyWebhookSignature(payload, signature, secret));
    }

    @Test
    @DisplayName("verifyWebhookSignature returns false for invalid signature")
    void verifyWebhook_invalid() {
        assertFalse(PeyemClient.verifyWebhookSignature("payload", "fake_sig", "secret"));
    }

    // ── constructor ─────────────────────────────────────────────────────

    @Test
    @DisplayName("Constructor throws PeyemException when no key is provided")
    void constructor_throwsWithNoKey() {
        assertThrows(PeyemException.class, () -> new PeyemClient("", null));
    }
}
