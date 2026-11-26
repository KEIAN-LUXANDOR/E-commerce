package com.keianluxandor.backend.invoice;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.keianluxandor.backend.auth.AuthUser;

@RestController
public class InvoiceController {

    private final InvoicePdfService invoicePdfService;

    public InvoiceController(InvoicePdfService invoicePdfService) {
        this.invoicePdfService = invoicePdfService;
    }

    // Owner of the order, or an admin (the admin order page links here too)
    @GetMapping("/api/v1/account/orders/{orderNumber}/invoice")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal AuthUser user,
                                           @PathVariable("orderNumber") String orderNumber) {
        InvoicePdfService.InvoicePdf pdf = invoicePdfService.forOrder(orderNumber, user);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(pdf.invoiceNumber() + ".pdf").build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(pdf.bytes());
    }
}
