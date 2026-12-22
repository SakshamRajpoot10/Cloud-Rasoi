package com.palais.identity.phoneemail;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "phone_email_attempts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PhoneEmailAttempt {
    @Id
    @Column(name = "attempt_id", length = 64)
    private String attemptId;

    @Column(name = "browser_hash", nullable = false, length = 128)
    private String browserHash;

    @Column(name = "state_hash", nullable = false, length = 128)
    private String stateHash;

    @Column(nullable = false, length = 32)
    @Builder.Default
    private String destination = "LOGIN";

    @Column(nullable = false, length = 24)
    @Builder.Default
    private String status = "PENDING"; // PENDING, CLAIMED, VERIFIED, FAILED

    @Column(name = "token_digest", unique = true, length = 128)
    private String tokenDigest;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @CreationTimestamp
    @Column(name = "created_at")
    private Instant createdAt;
}
