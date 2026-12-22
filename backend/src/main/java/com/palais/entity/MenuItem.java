package com.palais.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "menu_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MenuItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "public_id", unique = true, length = 64)
    private String publicId;

    private Long restaurantId;
    private String name;

    @Column(length = 1000)
    private String description;

    private double price;

    @Column(name = "price_paise")
    private long pricePaise;

    private String category;
    private boolean isVeg;
    private double rating;
    private String imageName;

    @Column(nullable = false)
    @Builder.Default
    private boolean available = true;

    @Column(name = "stock_qty", nullable = false)
    @Builder.Default
    private int stockQty = 50;

    @Version
    @Column(name = "stock_version")
    private Long stockVersion;

    @Column(name = "serving_info", length = 100)
    private String servingInfo;

    @Column(name = "spice_level", length = 40)
    private String spiceLevel;

    @Column(name = "ingredients_verified", length = 1000)
    private String ingredientsVerified;

    @Column(name = "allergen_status", length = 60)
    @Builder.Default
    private String allergenStatus = "UNKNOWN";
}
