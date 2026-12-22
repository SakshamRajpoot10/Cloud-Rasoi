package com.palais.identity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "otp_challenges")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OtpChallenge {
    @Id
    @Column(name = "challenge_id", length = 64)
    private String challengeId;

    @Column(nullable = false, length = 16)
    private String channel; // PHONE or EMAIL

    @Column(nullable = false, length = 255)
    private String target; // Normalized phone or lowercase email

    @Column(nullable = false, length = 24)
    private String purpose; // LOGIN, LINK_PHONE, RECOVERY

    @Column(name = "code_hash", nullable = false, length = 255)
    private String codeHash;

    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false)
    @Builder.Default
    private int attempts = 0;

    @Column(nullable = false)
    @Builder.Default
    private boolean consumed = false;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @CreationTimestamp
    @Column(name = "created_at")
    private Instant createdAt;
}
