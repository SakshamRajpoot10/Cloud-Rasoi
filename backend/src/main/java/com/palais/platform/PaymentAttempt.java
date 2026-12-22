package com.palais.platform;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "payment_attempts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentAttempt {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(nullable = false, length = 40)
    private String provider;

    @Column(name = "merchant_ref", nullable = false, unique = true, length = 120)
    private String merchantRef;

    @Column(name = "amount_paise", nullable = false)
    private long amountPaise;

    @Column(length = 3, nullable = false)
    @Builder.Default
    private String currency = "INR";

    @Column(nullable = false, length = 40)
    private String status;

    @CreationTimestamp
    @Column(name = "created_at")
    private Instant createdAt;
}
