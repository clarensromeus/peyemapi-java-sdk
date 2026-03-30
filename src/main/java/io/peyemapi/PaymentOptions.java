package io.peyemapi;

import java.util.HashMap;
import java.util.Map;

/**
 * Options for creating a payment.
 */
public class PaymentOptions {

    private final double amount;
    private final String referenceId;
    private String returnUrl = "";
    private String description = "Paiement commande";

    /**
     * @param amount      Amount in HTG (e.g. 500)
     * @param referenceId Unique order identifier (e.g. "ORDER-123")
     */
    public PaymentOptions(double amount, String referenceId) {
        this.amount = amount;
        this.referenceId = referenceId;
    }

    public PaymentOptions returnUrl(String returnUrl) {
        this.returnUrl = returnUrl;
        return this;
    }

    public PaymentOptions description(String description) {
        this.description = description;
        return this;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("amount", amount);
        map.put("referenceId", referenceId);
        map.put("returnUrl", returnUrl);
        map.put("description", description);
        return map;
    }
}
