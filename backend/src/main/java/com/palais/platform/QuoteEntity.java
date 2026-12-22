package com.palais.platform;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "quotes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuoteEntity {
    @Id
    @Column(name = "quote_id", length = 64)
    private String quoteId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "kitchen_public_id", nullable = false, length = 64)
    private String kitchenPublicId;

    @Column(name = "address_id")
    private Long addressId;

    @Column(name = "delivery_address", nullable = false, length = 500)
    private String deliveryAddress;

    @Column(name = "subtotal_paise", nullable = false)
    private long subtotalPaise;

    @Column(name = "delivery_fee_paise", nullable = false)
    private long deliveryFeePaise;

    @Column(name = "charges_paise", nullable = false)
    private long chargesPaise;

    @Column(name = "discount_paise", nullable = false)
    @Builder.Default
    private long discountPaise = 0L;

    @Column(name = "total_paise", nullable = false)
    private long totalPaise;

    @Column(length = 3, nullable = false)
    @Builder.Default
    private String currency = "INR";

    @Column(name = "items_json", nullable = false, length = 4000)
    private String itemsJson;

    @Column(nullable = false)
    @Builder.Default
    private boolean consumed = false;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @CreationTimestamp
    @Column(name = "created_at")
    private Instant createdAt;
}
