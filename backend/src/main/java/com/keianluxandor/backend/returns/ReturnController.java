package com.keianluxandor.backend.returns;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.keianluxandor.backend.auth.AuthUser;
import com.keianluxandor.backend.common.PageResponse;
import com.keianluxandor.backend.order.ReturnSummaryResponse;

@RestController
public class ReturnController {

    public record ReturnRequestBody(String reason, String details) {
    }

    // reject needs a note; refund needs refundPaise
    public record ActionBody(String note, Long refundPaise) {
    }

    private final ReturnService returnService;

    public ReturnController(ReturnService returnService) {
        this.returnService = returnService;
    }

    // Customer: ask to return a delivered order
    @PostMapping("/api/v1/account/orders/{orderNumber}/return")
    @ResponseStatus(HttpStatus.CREATED)
    public ReturnSummaryResponse request(@AuthenticationPrincipal AuthUser user,
                                         @PathVariable("orderNumber") String orderNumber,
                                         @RequestBody ReturnRequestBody body) {
        return returnService.request(user.id(), orderNumber,
                body == null ? null : body.reason(), body == null ? null : body.details());
    }

    // ---------- admin (everything under /api/v1/admin/** is ADMIN-only) ----------

    @GetMapping("/api/v1/admin/returns")
    public PageResponse<AdminReturnResponse> list(@RequestParam(required = false) OrderReturn.Status status,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return returnService.list(status, page, size);
    }

    @GetMapping("/api/v1/admin/returns/{id}")
    public AdminReturnResponse get(@PathVariable UUID id) {
        return returnService.get(id);
    }

    @PostMapping("/api/v1/admin/returns/{id}/approve")
    public AdminReturnResponse approve(@PathVariable UUID id, @RequestBody(required = false) ActionBody body,
                                       @AuthenticationPrincipal AuthUser admin) {
        return returnService.approve(id, note(body), admin);
    }

    @PostMapping("/api/v1/admin/returns/{id}/reject")
    public AdminReturnResponse reject(@PathVariable UUID id, @RequestBody(required = false) ActionBody body,
                                      @AuthenticationPrincipal AuthUser admin) {
        return returnService.reject(id, note(body), admin);
    }

    @PostMapping("/api/v1/admin/returns/{id}/receive")
    public AdminReturnResponse receive(@PathVariable UUID id, @RequestBody(required = false) ActionBody body,
                                       @AuthenticationPrincipal AuthUser admin) {
        return returnService.receive(id, note(body), admin);
    }

    @PostMapping("/api/v1/admin/returns/{id}/refund")
    public AdminReturnResponse refund(@PathVariable UUID id, @RequestBody(required = false) ActionBody body,
                                      @AuthenticationPrincipal AuthUser admin) {
        return returnService.refund(id, body == null ? null : body.refundPaise(), note(body), admin);
    }

    private static String note(ActionBody body) {
        return body == null ? null : body.note();
    }
}
