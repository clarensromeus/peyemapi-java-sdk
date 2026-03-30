# PeyemAPI Java SDK

A lightweight Java SDK for integrating [PeyemAPI](https://peyem.app) payments.
Works with **Spring Boot**, **Quarkus**, **Micronaut**, and plain Java (no framework required).

> **Requirements**: Java 11+, Maven 3.6+

## Installation

Add to your `pom.xml`:

```xml
<dependency>
  <groupId>io.peyemapi</groupId>
  <artifactId>peyemapi-sdk</artifactId>
  <version>1.0.0</version>
</dependency>
```

## Usage

### Initialize the Client

```java
import io.peyemapi.PeyemClient;

// Reads PEYEM_API_KEY from environment automatically
PeyemClient client = new PeyemClient();

// Or pass the key directly
PeyemClient client = new PeyemClient("sk_user_...");
```

### Spring Boot Bean

```java
@Configuration
public class PeyemConfig {
    @Bean
    public PeyemClient peyemClient(@Value("${peyem.api.key}") String key) {
        return new PeyemClient(key);
    }
}
```

### Create a Payment

```java
import io.peyemapi.PaymentOptions;
import java.util.Map;

Map<String, Object> response = client.createPayment(
    new PaymentOptions(500, "ORDER-123")
        .returnUrl("https://example.com/return")
        .description("Order payment")
);

String paymentUrl = (String) response.get("payment_url");
// Redirect your user to paymentUrl
```

### Check Payment Status

```java
Map<String, Object> status = client.checkStatus("ORDER-123");
System.out.println(status.get("status")); // "completed"
```

### Get Account Balance

```java
Map<String, Object> balance = client.getBalance();
System.out.println(balance.get("balance") + " " + balance.get("currency"));
// "12500 HTG"
```

### Webhook Verification

```java
// Spring Boot Controller example
@RestController
public class WebhookController {

    @PostMapping("/webhook")
    public ResponseEntity<Void> handleWebhook(
            @RequestBody String payload,
            @RequestHeader("X-Webhook-Signature") String signature) {

        String secret = System.getenv("PEYEM_WEBHOOK_SECRET");
        if (!PeyemClient.verifyWebhookSignature(payload, signature, secret)) {
            return ResponseEntity.status(401).build();
        }

        // Process the event...
        return ResponseEntity.ok().build();
    }
}
```

## Error Handling

```java
import io.peyemapi.PeyemException;

try {
    Map<String, Object> payment = client.createPayment(
        new PaymentOptions(500, "ORDER-123").returnUrl("")
    );
} catch (PeyemException e) {
    System.err.println("API Error [" + e.getStatusCode() + "]: " + e.getMessage());
}
```

## Environment Variables

| Variable | Description |
|---|---|
| `PEYEM_API_KEY` | Your secret API key |
| `PEYEM_API_URL` | Override the API base URL (optional) |
| `PEYEM_WEBHOOK_SECRET` | Your webhook signing secret |

Copy `.env.example` → `.env` and fill in your credentials.

## Running Tests

```bash
mvn test
```

## Publishing to Maven Central

```bash
mvn deploy -P release
```

## License

MIT
