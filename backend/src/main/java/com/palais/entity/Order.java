package com.palais.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "orders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Order {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "public_id", unique = true, length = 64)
    private String publicId;

    private Long userId;

    @Column(name = "kitchen_public_id", length = 64)
    private String kitchenPublicId;

    private String customerName;
    private String address;
    private double totalAmount;

    @Column(name = "subtotal_paise")
    private Long subtotalPaise;

    @Column(name = "delivery_fee_paise")
    private Long deliveryFeePaise;

    @Column(name = "charges_paise")
    private Long chargesPaise;

    @Column(name = "total_paise")
    private Long totalPaise;

    @Column(length = 3)
    @Builder.Default
    private String currency = "INR";

    private String status;
    private String paymentMethod;
    private String paymentStatus;
    private String transactionId;

    @Column(name = "assigned_rider_id")
    private Long assignedRiderId;

    @Column(name = "quote_id", length = 64)
    private String quoteId;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(name = "created_at")
    private Instant createdAt;
}
