package com.keianluxandor.backend.admin;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.keianluxandor.backend.auth.AuthUser;
import com.keianluxandor.backend.common.PageResponse;
import com.keianluxandor.backend.order.OrderStatus;

import jakarta.validation.Valid;

// ADMIN only: SecurityConfig protects everything under /api/v1/admin/**
@RestController
public class AdminOrderController {

    public record CancelRequest(String reason) {
    }

    public record NoteRequest(String text) {
    }

    private final AdminOrderService adminOrderService;

    public AdminOrderController(AdminOrderService adminOrderService) {
        this.adminOrderService = adminOrderService;
    }

    // e.g. /api/v1/admin/orders?status=PAID&q=riya&from=2026-10-01&to=2026-10-31&page=0&size=20
    @GetMapping("/api/v1/admin/orders")
    public PageResponse<AdminOrderSummary> listOrders(
            @RequestParam(name = "status", required = false) OrderStatus status,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(name = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return adminOrderService.listOrders(status, q, from, to, page, size);
    }

    @GetMapping("/api/v1/admin/orders/stats")
    public AdminOrderStats stats() {
        return adminOrderService.stats();
    }

    @GetMapping("/api/v1/admin/orders/{orderNumber}")
    public AdminOrderDetail getOrder(@PathVariable("orderNumber") String orderNumber) {
        return adminOrderService.getOrder(orderNumber);
    }

    @PostMapping("/api/v1/admin/orders/{orderNumber}/ship")
    public AdminOrderDetail ship(@PathVariable("orderNumber") String orderNumber,
                                 @Valid @RequestBody ShipRequest request,
                                 @AuthenticationPrincipal AuthUser admin) {
        return adminOrderService.ship(orderNumber, request, admin);
    }

    @PostMapping("/api/v1/admin/orders/{orderNumber}/deliver")
    public AdminOrderDetail deliver(@PathVariable("orderNumber") String orderNumber,
                                    @AuthenticationPrincipal AuthUser admin) {
        return adminOrderService.deliver(orderNumber, admin);
    }

    // Paid orders are refunded in full automatically through Razorpay
    @PostMapping("/api/v1/admin/orders/{orderNumber}/cancel")
    public AdminOrderDetail cancel(@PathVariable("orderNumber") String orderNumber,
                                   @RequestBody CancelRequest request,
                                   @AuthenticationPrincipal AuthUser admin) {
        return adminOrderService.cancel(orderNumber, request == null ? null : request.reason(), admin);
    }

    @PostMapping("/api/v1/admin/orders/{orderNumber}/notes")
    public AdminOrderDetail addNote(@PathVariable("orderNumber") String orderNumber,
                                    @RequestBody NoteRequest request,
                                    @AuthenticationPrincipal AuthUser admin) {
        return adminOrderService.addNote(orderNumber, request == null ? null : request.text(), admin);
    }

    // What to pack: paid orders waiting to be shipped, oldest payment first
    @GetMapping("/api/v1/admin/packing")
    public List<PackingOrder> packing() {
        return adminOrderService.packingList();
    }
}
