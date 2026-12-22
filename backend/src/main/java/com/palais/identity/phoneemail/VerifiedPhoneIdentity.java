package com.palais.identity.phoneemail;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "verified_phone_identities")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VerifiedPhoneIdentity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "phone_e164", nullable = false, unique = true, length = 16)
    private String phoneE164;

    @Column(nullable = false, length = 32)
    @Builder.Default
    private String provider = "PHONE_EMAIL";

    @Column(name = "verified_at", nullable = false)
    private Instant verifiedAt;
}
