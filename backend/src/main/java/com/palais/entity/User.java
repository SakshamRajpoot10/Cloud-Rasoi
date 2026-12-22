package com.palais.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = {"password"})
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "public_id", unique = true, length = 64)
    private String publicId;

    @Column(unique = true, nullable = false, length = 100)
    private String username;

    @JsonIgnore
    @Column(nullable = false, length = 255)
    private String password;

    private String email;
    private String phone;
    private String address;

    @Column(nullable = false, length = 40)
    @Builder.Default
    private String role = "CUSTOMER";

    @Column(name = "reset_required", nullable = false)
    @Builder.Default
    private boolean resetRequired = false;

    @Column(name = "assigned_kitchen_id", length = 64)
    private String assignedKitchenId;

    @Column(name = "assigned_zone", length = 100)
    private String assignedZone;

    @CreationTimestamp
    @Column(name = "created_at")
    private Instant createdAt;
}
