package com.palais.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "restaurants")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Restaurant {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "public_id", unique = true, length = 64)
    private String publicId;

    private String name;
    private String cuisines;
    private double rating;
    private int deliveryTimeMinutes;
    private int costForTwo;
    private String imageName;
    private String location;

    @Column(name = "service_zone", length = 100)
    private String serviceZone;

    private Double latitude;
    private Double longitude;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "open_hours", length = 100)
    @Builder.Default
    private String openHours = "09:00-22:30 IST";

    @Column(name = "delivery_fee_paise", nullable = false)
    @Builder.Default
    private long deliveryFeePaise = 4000L;

    @Column(name = "charge_paise", nullable = false)
    @Builder.Default
    private long chargePaise = 2000L;
}
