package com.keianluxandor.backend.delivery;

import java.util.Comparator;
import java.util.Locale;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.keianluxandor.backend.address.Countries;
import com.keianluxandor.backend.address.ShippingCountries;
import com.keianluxandor.backend.common.BadRequestException;

// Public delivery check on the diamond page: country + postal code -> delivery days.
// The most specific rule wins (a matching postal prefix beats the whole-country rule).
// Countries switched off in SHIPPING_COUNTRIES are never serviceable, whatever the rules say.
@RestController
public class DeliveryController {

    private final DeliveryRuleRepository repository;
    private final ShippingCountries shippingCountries;

    public DeliveryController(DeliveryRuleRepository repository, ShippingCountries shippingCountries) {
        this.repository = repository;
        this.shippingCountries = shippingCountries;
    }

    @GetMapping({"/api/v1/delivery/pincode/{code}", "/api/v1/pincodes/{code}"})
    @Transactional(readOnly = true)
    public DeliveryCheckResponse check(@PathVariable String code,
                                       @RequestParam(name = "countryCode", defaultValue = "IN") String countryCode) {
        String country = countryCode.trim().toUpperCase(Locale.ROOT);
        if (!Countries.isValidCode(country)) {
            throw new BadRequestException("Unknown country.");
        }
        String postal = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        if (!postal.matches("^[A-Z0-9][A-Z0-9 -]{1,8}[A-Z0-9]$")) {
            throw new BadRequestException("Enter a valid postal code.");
        }
        if ("IN".equals(country) && !postal.matches("^[1-9][0-9]{5}$")) {
            throw new BadRequestException("Enter a valid 6-digit PIN code.");
        }
        String compact = postal.replaceAll("[ -]", "");

        if (!shippingCountries.isAllowed(country)) {
            return new DeliveryCheckResponse(postal, country, false, null, null, null, null,
                    "We don't deliver to " + Countries.name(country) + " yet.");
        }
        return repository.findByCountryCode(country).stream()
                .filter(r -> r.getPostalPrefix() == null || compact.startsWith(r.getPostalPrefix()))
                .max(Comparator.comparingInt(r -> r.getPostalPrefix() == null ? 0 : r.getPostalPrefix().length()))
                .map(r -> new DeliveryCheckResponse(postal, country, r.isServiceable(), null, null,
                        r.isServiceable() ? r.getMinDays() : null, r.isServiceable() ? r.getMaxDays() : null,
                        r.getNote()))
                .orElseGet(() -> new DeliveryCheckResponse(postal, country, false, null, null, null, null,
                        "We don't deliver to " + Countries.name(country) + " yet."));
    }
}
