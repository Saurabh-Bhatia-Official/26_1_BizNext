package com.biznext.erp.offers;

import com.biznext.erp.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class OfferService {
    private static final Set<String> ALLOWED_OFFER_TYPES = Set.of(
            "buy_x_get_y", "festival", "loyalty", "bulk", "first_purchase",
            "bill_amount", "product_discount", "percentage", "flat"
    );
    private static final Set<String> ALLOWED_DISCOUNT_TYPES = Set.of(
            "percentage", "fixed", "flat", "free_product"
    );
    private static final Set<String> ALLOWED_APPLY_TO = Set.of(
            "all", "category", "product"
    );

    private final OfferRepository repository;
    private final JdbcTemplate jdbc;

    public OfferService(OfferRepository repository, JdbcTemplate jdbc) {
        this.repository = repository;
        this.jdbc = jdbc;
    }

    public List<OfferEntity> list(Long businessId) {
        return repository.findByBusinessIdOrderByCreatedAtDesc(businessId);
    }

    @Transactional
    public OfferEntity create(OfferRequest request) {
        validate(request);
        OfferEntity entity = new OfferEntity();
        apply(entity, request);
        return repository.save(entity);
    }

    @Transactional
    public OfferEntity update(Long id, Long businessId, OfferRequest request) {
        if (!businessId.equals(request.businessId())) {
            throw new ApiException("Access denied: offer cannot be moved to another business.", HttpStatus.FORBIDDEN);
        }
        OfferEntity entity = repository.findById(id)
                .orElseThrow(() -> new ApiException("Offer not found.", HttpStatus.NOT_FOUND));
        if (!businessId.equals(entity.getBusinessId())) {
            throw new ApiException("Access denied: offer does not belong to this business.", HttpStatus.FORBIDDEN);
        }
        validate(request);
        apply(entity, request);
        return repository.save(entity);
    }

    @Transactional
    public void delete(Long id, Long businessId) {
        OfferEntity entity = repository.findById(id)
                .orElseThrow(() -> new ApiException("Offer not found.", HttpStatus.NOT_FOUND));
        if (businessId != null && !businessId.equals(entity.getBusinessId())) {
            throw new ApiException("Access denied: offer does not belong to this business.", HttpStatus.FORBIDDEN);
        }
        repository.delete(entity);
    }

    private void validate(OfferRequest request) {
        String offerType = request.offerType().trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_OFFER_TYPES.contains(offerType)) {
            throw new ApiException("Invalid offerType.", HttpStatus.BAD_REQUEST);
        }
        String discountType = request.discountType().trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_DISCOUNT_TYPES.contains(discountType)) {
            throw new ApiException("Invalid discountType. Allowed values: percentage, fixed, flat, free_product.",
                    HttpStatus.BAD_REQUEST);
        }
        if ("percentage".equals(discountType) && request.discountValue() != null && request.discountValue() > 100.0) {
            throw new ApiException("Percentage discount value must not exceed 100.", HttpStatus.BAD_REQUEST);
        }
        if (request.startDate() != null && request.endDate() != null
                && request.endDate().isBefore(request.startDate())) {
            throw new ApiException("endDate must not be before startDate.", HttpStatus.BAD_REQUEST);
        }
        String applyTo = request.applyTo() == null || request.applyTo().isBlank()
                ? "all" : request.applyTo().trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_APPLY_TO.contains(applyTo)) {
            throw new ApiException("Invalid applyTo. Allowed values: all, category, product.", HttpStatus.BAD_REQUEST);
        }
        if (!"all".equals(applyTo)) {
            if (request.targetId() == null) {
                throw new ApiException("targetId is required when applyTo is '" + applyTo + "'.", HttpStatus.BAD_REQUEST);
            }
            String table = "category".equals(applyTo) ? "product_categories" : "products";
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT id, business_id FROM " + table + " WHERE id = ?", request.targetId());
            if (rows.isEmpty()) {
                throw new ApiException("Target " + applyTo + " not found.", HttpStatus.NOT_FOUND);
            }
            if (!request.businessId().equals(((Number) rows.get(0).get("business_id")).longValue())) {
                throw new ApiException("Access denied: target " + applyTo + " does not belong to this business.",
                        HttpStatus.FORBIDDEN);
            }
        }
    }

    private static void apply(OfferEntity entity, OfferRequest request) {
        entity.setBusinessId(request.businessId());
        entity.setName(request.name().trim());
        entity.setOfferType(request.offerType().trim().toLowerCase(Locale.ROOT));
        entity.setDiscountType(request.discountType().trim().toLowerCase(Locale.ROOT));
        entity.setDiscountValue(request.discountValue() == null ? BigDecimal.ZERO : BigDecimal.valueOf(request.discountValue()));
        entity.setMinQty(request.minQty() == null ? BigDecimal.ZERO : BigDecimal.valueOf(request.minQty()));
        entity.setMinAmount(request.minAmount() == null ? BigDecimal.ZERO : BigDecimal.valueOf(request.minAmount()));
        entity.setApplyTo(request.applyTo() == null || request.applyTo().isBlank()
                ? "all" : request.applyTo().trim().toLowerCase(Locale.ROOT));
        entity.setTargetId(request.targetId());
        entity.setBuyQty(request.buyQty() == null ? BigDecimal.ZERO : BigDecimal.valueOf(request.buyQty()));
        entity.setGetQty(request.getQty() == null ? BigDecimal.ZERO : BigDecimal.valueOf(request.getQty()));
        entity.setStartDate(request.startDate());
        entity.setEndDate(request.endDate());
        entity.setActive(request.active() == null || request.active());
        entity.setPosterUrl(request.posterUrl());
        entity.setPosterPublicId(request.posterPublicId());
    }
}
