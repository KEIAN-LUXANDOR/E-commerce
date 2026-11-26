package com.keianluxandor.backend.enquiry;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.keianluxandor.backend.auth.AuthUser;
import com.keianluxandor.backend.auth.MessageResponse;
import com.keianluxandor.backend.common.CountingRateLimiter;
import com.keianluxandor.backend.common.PageResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
public class EnquiryController {

    public record StatusRequest(Enquiry.Status status) {
    }

    private final EnquiryService enquiryService;

    public EnquiryController(EnquiryService enquiryService) {
        this.enquiryService = enquiryService;
    }

    // Public: no login needed. If the visitor is logged in, the enquiry is linked to their account.
    @PostMapping("/api/v1/enquiries")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse submit(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody EnquiryRequest request,
                                  HttpServletRequest http) {
        enquiryService.submit(request, user == null ? null : user.id(), CountingRateLimiter.clientIp(http));
        return new MessageResponse(request.type() == Enquiry.Type.VIEWING
                ? "Thank you! We'll contact you shortly to confirm your appointment."
                : "Thank you! A gemologist will get back to you shortly.");
    }

    // ---------- admin ----------

    @GetMapping("/api/v1/admin/enquiries")
    public PageResponse<EnquiryResponse> list(@RequestParam(required = false) Enquiry.Status status,
                                              @RequestParam(required = false) Enquiry.Type type,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return enquiryService.list(status, type, page, size);
    }

    @PutMapping("/api/v1/admin/enquiries/{id}/status")
    public EnquiryResponse setStatus(@PathVariable UUID id, @RequestBody StatusRequest request) {
        return enquiryService.setStatus(id, request == null ? null : request.status());
    }
}
