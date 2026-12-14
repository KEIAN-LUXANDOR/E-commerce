package com.keianluxandor.backend.admin;

import java.time.Instant;
import java.util.List;

// Packing list: what to pick and where it goes. No prices.
public record PackingOrder(String orderNumber, Instant paidAt, ShipTo shipTo, List<Item> items) {

    public record ShipTo(String fullName, String city, String state, String pincode, String countryCode) {
    }

    public record Item(String sku, String productName, String description, String imageUrl, String certificateNumber) {
    }
}
