package com.palais.identity.phoneemail;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface PhoneEmailAttemptRepository extends JpaRepository<PhoneEmailAttempt, String> {
    Optional<PhoneEmailAttempt> findByTokenDigest(String tokenDigest);
    boolean existsByTokenDigest(String tokenDigest);
}
