package com.keianluxandor.backend.newsletter;

import java.net.URI;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.keianluxandor.backend.auth.MessageResponse;
import com.keianluxandor.backend.common.CountingRateLimiter;

import jakarta.servlet.http.HttpServletRequest;

@RestController
public class NewsletterController {

    public record SubscribeRequest(String email) {
    }

    private final NewsletterService newsletterService;
    private final String frontendUrl;

    public NewsletterController(NewsletterService newsletterService, @Value("${app.frontend-url}") String frontendUrl) {
        this.newsletterService = newsletterService;
        this.frontendUrl = frontendUrl;
    }

    // Always 202 with the same message (never reveals whether the address was already subscribed)
    @PostMapping("/api/v1/newsletter")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse subscribe(@RequestBody SubscribeRequest request, HttpServletRequest http) {
        newsletterService.subscribe(request == null ? null : request.email(), CountingRateLimiter.clientIp(http));
        return new MessageResponse("Thank you! Please check your inbox and confirm your subscription.");
    }

    // Links in emails: answer by sending the visitor to the website with the result in the address
    @GetMapping("/api/v1/newsletter/confirm")
    public ResponseEntity<Void> confirm(@RequestParam(required = false) String token) {
        return redirect(newsletterService.confirm(token) ? "confirmed" : "invalid-link");
    }

    @GetMapping("/api/v1/newsletter/unsubscribe")
    public ResponseEntity<Void> unsubscribe(@RequestParam(required = false) String token) {
        return redirect(newsletterService.unsubscribe(token) ? "unsubscribed" : "invalid-link");
    }

    private ResponseEntity<Void> redirect(String result) {
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create(frontendUrl + "/?newsletter=" + result)).build();
    }
}
