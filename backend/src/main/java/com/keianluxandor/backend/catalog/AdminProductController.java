package com.keianluxandor.backend.catalog;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.keianluxandor.backend.common.PageResponse;

import jakarta.validation.Valid;

// Admin catalogue. ADMIN only: SecurityConfig protects everything under /api/v1/admin/**
@RestController
@RequestMapping("/api/v1/admin/products")
public class AdminProductController {

    public record StatusRequest(ProductStatus status) {
    }

    public record ReorderRequest(List<UUID> imageIds) {
    }

    private final AdminProductService adminProductService;
    private final ProductImportService importService;

    public AdminProductController(AdminProductService adminProductService, ProductImportService importService) {
        this.adminProductService = adminProductService;
        this.importService = importService;
    }

    // ?q=oval&status=ACTIVE&origin=LAB_GROWN&page=0&size=20 (q: name, slug, SKU or report number)
    @GetMapping
    public PageResponse<AdminProductResponse> list(@RequestParam(required = false) String q,
                                                   @RequestParam(required = false) ProductStatus status,
                                                   @RequestParam(required = false) DiamondGrades.Origin origin,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return adminProductService.list(q, status, origin, page, size);
    }

    @GetMapping("/{id}")
    public AdminProductResponse get(@PathVariable UUID id) {
        return adminProductService.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminProductResponse create(@Valid @RequestBody AdminProductRequest request) {
        return adminProductService.create(request);
    }

    @PutMapping("/{id}")
    public AdminProductResponse update(@PathVariable UUID id, @Valid @RequestBody AdminProductRequest request) {
        return adminProductService.update(id, request);
    }

    @PutMapping("/{id}/status")
    public AdminProductResponse setStatus(@PathVariable UUID id, @RequestBody StatusRequest request) {
        return adminProductService.setStatus(id, request == null ? null : request.status());
    }

    // Only diamonds never ordered; others must be archived
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        adminProductService.delete(id);
    }

    // multipart/form-data: file (JPEG, PNG or WebP, max 10 MB) and altText
    @PostMapping("/{id}/images")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminImageResponse uploadImage(@PathVariable UUID id,
                                          @RequestPart("file") MultipartFile file,
                                          @RequestParam(name = "altText", required = false) String altText) {
        return adminProductService.uploadImage(id, file, altText);
    }

    @DeleteMapping("/{id}/images/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteImage(@PathVariable UUID id, @PathVariable UUID imageId) {
        adminProductService.deleteImage(id, imageId);
    }

    // The first id becomes the main photo
    @PutMapping("/{id}/images/order")
    public List<AdminImageResponse> reorderImages(@PathVariable UUID id, @RequestBody ReorderRequest request) {
        return adminProductService.reorderImages(id, request == null ? null : request.imageIds());
    }

    // multipart/form-data: file (CSV). dryRun=true checks only and saves nothing.
    @PostMapping("/import")
    public ImportResult importCsv(@RequestPart("file") MultipartFile file,
                                  @RequestParam(name = "dryRun", defaultValue = "true") boolean dryRun) {
        return importService.importCsv(file, dryRun);
    }
}
