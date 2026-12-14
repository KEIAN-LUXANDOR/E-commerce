package com.keianluxandor.backend.seller;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.keianluxandor.backend.auth.AuthUser;
import com.keianluxandor.backend.common.PageResponse;

import jakarta.validation.Valid;

// ADMIN only: SecurityConfig protects everything under /api/v1/admin/**
@RestController
@RequestMapping("/api/v1/admin/sellers")
public class AdminSellerController {

    private final AdminSellerService adminSellerService;

    public AdminSellerController(AdminSellerService adminSellerService) {
        this.adminSellerService = adminSellerService;
    }

    // e.g. /api/v1/admin/sellers?status=PENDING&q=shah&page=0&size=20
    @GetMapping
    public PageResponse<SellerResponse> list(
            @RequestParam(name = "status", required = false) SellerStatus status,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return adminSellerService.list(status, q, page, size);
    }

    @GetMapping("/{id}")
    public SellerResponse get(@PathVariable("id") UUID id) {
        return adminSellerService.get(id);
    }

    // Body is optional: {"note": "Welcome aboard"}
    @PostMapping("/{id}/approve")
    public SellerResponse approve(@PathVariable("id") UUID id,
                                  @Valid @RequestBody(required = false) SellerDecisionRequest body,
                                  @AuthenticationPrincipal AuthUser admin) {
        return adminSellerService.approve(id, admin.id(), body == null ? null : body.note());
    }

    // Body required: {"note": "reason the seller will see"}
    @PostMapping("/{id}/reject")
    public SellerResponse reject(@PathVariable("id") UUID id,
                                 @Valid @RequestBody SellerDecisionRequest body,
                                 @AuthenticationPrincipal AuthUser admin) {
        return adminSellerService.reject(id, admin.id(), body.note());
    }

    // Body required: {"note": "reason the seller will see"}
    @PostMapping("/{id}/suspend")
    public SellerResponse suspend(@PathVariable("id") UUID id,
                                  @Valid @RequestBody SellerDecisionRequest body,
                                  @AuthenticationPrincipal AuthUser admin) {
        return adminSellerService.suspend(id, admin.id(), body.note());
    }
}