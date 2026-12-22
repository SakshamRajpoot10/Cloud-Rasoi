package com.palais.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "order_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long orderId;
    private Long menuItemId;
    private String name;
    private int quantity;
    private double price;

    @Column(name = "price_paise")
    private Long pricePaise;

    @Column(name = "is_veg")
    private Boolean isVeg;
}
