package com.keianluxandor.backend.banner;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.keianluxandor.backend.common.BadRequestException;
import com.keianluxandor.backend.common.NotFoundException;

import jakarta.validation.Valid;

@RestController
public class BannerController {

    private final BannerRepository repository;

    public BannerController(BannerRepository repository) {
        this.repository = repository;
    }

    // Public: banners live right now. Browsers and CDNs may keep the answer for 5 minutes.
    @GetMapping("/api/v1/banners/active")
    @Transactional(readOnly = true)
    public ResponseEntity<List<BannerResponse>> active() {
        List<BannerResponse> live = repository.findLive(Instant.now()).stream().map(BannerResponse::from).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(5, TimeUnit.MINUTES).cachePublic()).body(live);
    }

    // ---------- admin (not used by the website yet; see docs/API-DESIGN-UNWIRED-PAGES.md) ----------

    @GetMapping("/api/v1/admin/banners")
    @Transactional(readOnly = true)
    public List<BannerResponse> list() {
        return repository.findAllByOrderBySortOrderAscStartsAtDesc().stream().map(BannerResponse::from).toList();
    }

    @PostMapping("/api/v1/admin/banners")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public BannerResponse create(@Valid @RequestBody BannerRequest request) {
        checkDates(request);
        return BannerResponse.from(repository.save(new Banner(request)));
    }

    @PutMapping("/api/v1/admin/banners/{id}")
    @Transactional
    public BannerResponse update(@PathVariable UUID id, @Valid @RequestBody BannerRequest request) {
        checkDates(request);
        Banner banner = repository.findById(id).orElseThrow(() -> new NotFoundException("Banner not found."));
        banner.apply(request);
        return BannerResponse.from(banner);
    }

    @DeleteMapping("/api/v1/admin/banners/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable UUID id) {
        if (!repository.existsById(id)) {
            throw new NotFoundException("Banner not found.");
        }
        repository.deleteById(id);
    }

    private static void checkDates(BannerRequest request) {
        if (!request.endsAt().isAfter(request.startsAt())) {
            throw new BadRequestException("The end date must be after the start date.");
        }
    }
}
