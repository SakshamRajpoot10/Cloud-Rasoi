package com.palais.identity.phoneemail;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface VerifiedPhoneIdentityRepository extends JpaRepository<VerifiedPhoneIdentity, Long> {
    Optional<VerifiedPhoneIdentity> findByPhoneE164(String phoneE164);
    Optional<VerifiedPhoneIdentity> findByUserId(Long userId);
}
