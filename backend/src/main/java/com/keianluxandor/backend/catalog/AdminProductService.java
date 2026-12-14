package com.keianluxandor.backend.catalog;

import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.keianluxandor.backend.common.BadRequestException;
import com.keianluxandor.backend.common.ConflictException;
import com.keianluxandor.backend.common.NotFoundException;
import com.keianluxandor.backend.common.PageResponse;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;

// Admin catalogue: diamonds of every status, their price and stock, and their photos.
// One product = one diamond = one variant (price, stock) + one diamond_details row + photos.
@Service
public class AdminProductService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_IMAGES = 20;
    private static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024;

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductImageRepository imageRepository;
    private final DiamondDetailsRepository diamondRepository;
    private final ImageStorage imageStorage;
    private final NamedParameterJdbcTemplate jdbc;
    private final String storeCurrency;

    @PersistenceContext
    private EntityManager entityManager;

    public AdminProductService(ProductRepository productRepository,
                               ProductVariantRepository variantRepository,
                               ProductImageRepository imageRepository,
                               DiamondDetailsRepository diamondRepository,
                               ImageStorage imageStorage,
                               NamedParameterJdbcTemplate jdbc,
                               @Value("${app.store.currency:USD}") String storeCurrency) {
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.imageRepository = imageRepository;
        this.diamondRepository = diamondRepository;
        this.imageStorage = imageStorage;
        this.jdbc = jdbc;
        this.storeCurrency = storeCurrency;
    }

    // ---------- reading ----------

    // q matches the name, slug, SKU or report number
    @Transactional(readOnly = true)
    public PageResponse<AdminProductResponse> list(String q, ProductStatus status, DiamondGrades.Origin origin,
                                                   int page, int size) {
        PageRequest pageRequest = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")));
        Page<Product> result = productRepository.findAll(filter(q, status, origin), pageRequest);
        return new PageResponse<>(toResponses(result.getContent()), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public AdminProductResponse get(UUID id) {
        return toResponses(List.of(find(id))).get(0);
    }

    // ---------- writing ----------

    @Transactional
    public AdminProductResponse create(AdminProductRequest request) {
        checkPrices(request);
        if (variantRepository.findBySkuIgnoreCase(request.sku()).isPresent()) {
            throw new ConflictException("A diamond with SKU " + request.sku() + " already exists.");
        }
        checkCertificateFree(request.diamond(), null);
        String slug = request.slug() != null ? request.slug() : uniqueSlug(request.name(), null);
        if (productRepository.existsBySlug(slug)) {
            throw new ConflictException("The web address (slug) " + slug + " is already used by another diamond.");
        }

        Product product = productRepository.saveAndFlush(
                new Product(slug, request.name(), request.description(), request.status()));
        DiamondDetails diamond = new DiamondDetails(product.getId());
        diamond.apply(request.diamond());
        diamondRepository.save(diamond);
        variantRepository.save(new ProductVariant(product.getId(), request.sku(), request.name(),
                request.pricePaise(), request.mrpPaise(), request.stockQuantity()));
        flushAndRefresh(product);
        return get(product.getId());
    }

    @Transactional
    public AdminProductResponse update(UUID id, AdminProductRequest request) {
        Product product = find(id);
        checkPrices(request);
        variantRepository.findBySkuIgnoreCase(request.sku())
                .filter(v -> !v.getProductId().equals(id))
                .ifPresent(v -> {
                    throw new ConflictException("Another diamond already uses SKU " + request.sku() + ".");
                });
        checkCertificateFree(request.diamond(), id);
        String slug = request.slug() != null ? request.slug() : product.getSlug();
        if (productRepository.existsBySlugAndIdNot(slug, id)) {
            throw new ConflictException("The web address (slug) " + slug + " is already used by another diamond.");
        }

        product.update(slug, request.name(), request.description(), request.status());
        DiamondDetails diamond = diamondRepository.findById(id).orElseGet(() -> new DiamondDetails(id));
        diamond.apply(request.diamond());
        diamondRepository.save(diamond);

        List<ProductVariant> variants = variantRepository.findByProductIdOrderBySortOrderAsc(id);
        if (variants.isEmpty()) {
            variantRepository.save(new ProductVariant(id, request.sku(), request.name(),
                    request.pricePaise(), request.mrpPaise(), request.stockQuantity()));
        } else {
            // Prices of orders already placed are copies on the order, so they don't change
            variants.get(0).update(request.sku(), request.name(), request.pricePaise(), request.mrpPaise(),
                    request.stockQuantity());
        }
        flushAndRefresh(product);
        return get(id);
    }

    @Transactional
    public AdminProductResponse setStatus(UUID id, ProductStatus status) {
        if (status == null) {
            throw new BadRequestException("Status is required.");
        }
        Product product = find(id);
        product.changeStatus(status);
        flushAndRefresh(product);
        return get(id);
    }

    // Only for diamonds that were never in a paid order; others must be archived (orders keep pointing at them)
    @Transactional
    public void delete(UUID id) {
        Product product = find(id);
        if (everOrdered(List.of(id)).contains(id)) {
            throw new ConflictException("This diamond has been ordered, so it can't be deleted. Archive it instead.");
        }
        List<ProductImage> images = imageRepository.findByProductIdOrderBySortOrderAsc(id);
        productRepository.delete(product);   // variants, photos and grades go with it (ON DELETE CASCADE)
        productRepository.flush();
        images.forEach(image -> imageStorage.delete(image.getUrl()));
    }

    // ---------- photos ----------

    @Transactional
    public AdminImageResponse uploadImage(UUID productId, MultipartFile file, String altText) {
        find(productId);
        if (!imageStorage.isConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Photo uploads are not set up yet (Azure Blob Storage settings are missing).");
        }
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Please choose a photo to upload.");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw new BadRequestException("A photo can be at most 10 MB.");
        }
        List<ProductImage> existing = imageRepository.findByProductIdOrderBySortOrderAsc(productId);
        if (existing.size() >= MAX_IMAGES) {
            throw new BadRequestException("A diamond can have at most " + MAX_IMAGES + " photos.");
        }
        byte[] data;
        try {
            data = file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("The photo could not be read. Please try again.");
        }
        ImageType type = ImageType.detect(data);
        if (type == null) {
            throw new BadRequestException("Only JPEG, PNG and WebP photos are allowed.");
        }
        String alt = altText == null || altText.isBlank() ? null : cut(altText.trim(), 300);

        String url = imageStorage.upload("products/" + productId + "/" + UUID.randomUUID() + type.extension,
                data, type.contentType);
        int nextOrder = existing.stream().mapToInt(ProductImage::getSortOrder).max().orElse(-1) + 1;
        ProductImage saved = imageRepository.save(new ProductImage(productId, url, alt, nextOrder));
        return AdminImageResponse.from(saved);
    }

    @Transactional
    public void deleteImage(UUID productId, UUID imageId) {
        ProductImage image = imageRepository.findById(imageId)
                .filter(i -> i.getProductId().equals(productId))
                .orElseThrow(() -> new NotFoundException("Photo not found."));
        imageRepository.delete(image);
        imageRepository.flush();
        List<ProductImage> rest = imageRepository.findByProductIdOrderBySortOrderAsc(productId);
        for (int i = 0; i < rest.size(); i++) {
            rest.get(i).moveTo(i);
        }
        imageStorage.delete(image.getUrl());
    }

    // New order of the photos: the first id becomes the main photo. Must list every photo exactly once.
    @Transactional
    public List<AdminImageResponse> reorderImages(UUID productId, List<UUID> imageIds) {
        find(productId);
        List<ProductImage> images = imageRepository.findByProductIdOrderBySortOrderAsc(productId);
        Set<UUID> current = images.stream().map(ProductImage::getId).collect(Collectors.toSet());
        if (imageIds == null || imageIds.size() != images.size() || !current.equals(new HashSet<>(imageIds))) {
            throw new BadRequestException("The new order must list every photo of this diamond exactly once.");
        }
        Map<UUID, ProductImage> byId = images.stream().collect(Collectors.toMap(ProductImage::getId, i -> i));
        for (int i = 0; i < imageIds.size(); i++) {
            byId.get(imageIds.get(i)).moveTo(i);
        }
        imageRepository.flush();
        return imageRepository.findByProductIdOrderBySortOrderAsc(productId).stream()
                .map(AdminImageResponse::from).toList();
    }

    // ---------- helpers ----------

    // Used by the CSV import: the product that has this SKU, if any
    @Transactional(readOnly = true)
    public UUID productIdBySku(String sku) {
        return variantRepository.findBySkuIgnoreCase(sku).map(ProductVariant::getProductId).orElse(null);
    }

    // Used by the CSV import: the product that already uses this lab + report number, if any
    @Transactional(readOnly = true)
    public UUID productIdByCertificate(DiamondGrades.Lab lab, String certificateNumber) {
        if (lab == null || certificateNumber == null) {
            return null;
        }
        return diamondRepository.findByLabAndCertificateNumber(lab, certificateNumber)
                .map(DiamondDetails::getProductId).orElse(null);
    }

    private void checkPrices(AdminProductRequest request) {
        if (request.mrpPaise() != null && request.mrpPaise() < request.pricePaise()) {
            throw new BadRequestException("The compare-at price can't be lower than the price.");
        }
    }

    private void checkCertificateFree(DiamondInput diamond, UUID ownId) {
        UUID other = productIdByCertificate(diamond.lab(), diamond.certificateNumber());
        if (other != null && !other.equals(ownId)) {
            throw new ConflictException(diamond.lab() + " report " + diamond.certificateNumber()
                    + " is already used by another diamond.");
        }
    }

    // "1.02 ct Oval Lab-grown Diamond" -> "1-02-ct-oval-lab-grown-diamond", with -2, -3... if taken
    String uniqueSlug(String name, UUID ownId) {
        String base = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
        if (base.isEmpty()) {
            base = "diamond";
        }
        base = cut(base, 180).replaceAll("-+$", "");
        String slug = base;
        for (int n = 2; ownId == null ? productRepository.existsBySlug(slug) : productRepository.existsBySlugAndIdNot(slug, ownId); n++) {
            slug = base + "-" + n;
        }
        return slug;
    }

    private Product find(UUID id) {
        return productRepository.findById(id).orElseThrow(() -> new NotFoundException("Diamond not found."));
    }

    // createdAt is filled in by the database, and fromPricePaise/carat are computed by it: read them back
    private void flushAndRefresh(Product product) {
        productRepository.flush();
        entityManager.refresh(product);
    }

    // Ids of products that have been in a paid order
    private Set<UUID> everOrdered(List<UUID> productIds) {
        if (productIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(jdbc.queryForList("""
                SELECT DISTINCT i.product_id FROM order_items i JOIN orders o ON o.id = i.order_id
                WHERE i.product_id IN (:ids) AND o.paid_at IS NOT NULL
                """, new MapSqlParameterSource("ids", productIds), UUID.class));
    }

    // Diamonds, photos, variants and "ever ordered" for a page of products in 4 queries
    private List<AdminProductResponse> toResponses(List<Product> products) {
        if (products.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = products.stream().map(Product::getId).toList();
        Map<UUID, DiamondDetails> diamonds = diamondRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(DiamondDetails::getProductId, d -> d));
        Map<UUID, List<ProductImage>> images = imageRepository.findByProductIdInOrderBySortOrderAsc(ids).stream()
                .collect(Collectors.groupingBy(ProductImage::getProductId));
        Map<UUID, List<ProductVariant>> variants = variantRepository.findByProductIdInOrderBySortOrderAsc(ids).stream()
                .collect(Collectors.groupingBy(ProductVariant::getProductId));
        Set<UUID> ordered = everOrdered(ids);

        List<AdminProductResponse> result = new ArrayList<>();
        for (Product p : products) {
            DiamondDetails d = diamonds.get(p.getId());
            List<ProductVariant> v = variants.getOrDefault(p.getId(), List.of());
            result.add(new AdminProductResponse(
                    p.getId(), p.getSlug(), p.getName(), p.getDescription(), p.getStatus(), storeCurrency,
                    d == null ? null : DiamondResponse.from(d),
                    images.getOrDefault(p.getId(), List.of()).stream().map(AdminImageResponse::from).toList(),
                    v.isEmpty() ? null : AdminProductResponse.Variant.from(v.get(0)),
                    ordered.contains(p.getId()),
                    p.getCreatedAt(),
                    p.getUpdatedAt()));
        }
        return result;
    }

    private static Specification<Product> filter(String q, ProductStatus status, DiamondGrades.Origin origin) {
        return (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (status != null) {
                conditions.add(cb.equal(root.get("status"), status));
            }
            if (origin != null) {
                Subquery<UUID> withOrigin = query.subquery(UUID.class);
                var d = withOrigin.from(DiamondDetails.class);
                withOrigin.select(d.<UUID>get("productId")).where(cb.equal(d.get("origin"), origin));
                conditions.add(root.get("id").in(withOrigin));
            }
            if (q != null && !q.isBlank()) {
                String text = cut(q.trim(), 100).toLowerCase(Locale.ROOT);
                String like = "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";

                Subquery<UUID> bySku = query.subquery(UUID.class);
                var v = bySku.from(ProductVariant.class);
                bySku.select(v.<UUID>get("productId")).where(cb.like(cb.lower(v.get("sku")), like, '\\'));

                Subquery<UUID> byCertificate = query.subquery(UUID.class);
                var d = byCertificate.from(DiamondDetails.class);
                byCertificate.select(d.<UUID>get("productId"))
                        .where(cb.like(cb.lower(d.get("certificateNumber")), like, '\\'));

                conditions.add(cb.or(
                        cb.like(cb.lower(root.get("name")), like, '\\'),
                        cb.like(cb.lower(root.get("slug")), like, '\\'),
                        root.get("id").in(bySku),
                        root.get("id").in(byCertificate)));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }

    // Photo type from the file's first bytes (not its name, which can lie)
    private enum ImageType {
        JPEG("image/jpeg", ".jpg"), PNG("image/png", ".png"), WEBP("image/webp", ".webp");

        final String contentType;
        final String extension;

        ImageType(String contentType, String extension) {
            this.contentType = contentType;
            this.extension = extension;
        }

        static ImageType detect(byte[] b) {
            if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
                return JPEG;
            }
            if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
                return PNG;
            }
            if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                    && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
                return WEBP;
            }
            return null;
        }
    }
}
