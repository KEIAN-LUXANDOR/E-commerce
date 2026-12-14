package com.keianluxandor.backend.delivery;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// Where we deliver and how long it takes (V26). Edited in the database for now.
@Entity
@Table(name = "delivery_rules")
public class DeliveryRule {

    @Id
    private UUID id;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    // null = the whole country
    @Column(name = "postal_prefix", length = 10)
    private String postalPrefix;

    @Column(nullable = false)
    private boolean serviceable;

    @Column(name = "min_days")
    private Integer minDays;

    @Column(name = "max_days")
    private Integer maxDays;

    @Column(length = 200)
    private String note;

    protected DeliveryRule() {
    }

    public UUID getId() { return id; }
    public String getCountryCode() { return countryCode; }
    public String getPostalPrefix() { return postalPrefix; }
    public boolean isServiceable() { return serviceable; }
    public Integer getMinDays() { return minDays; }
    public Integer getMaxDays() { return maxDays; }
    public String getNote() { return note; }
}
