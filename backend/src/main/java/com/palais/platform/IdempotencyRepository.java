package com.palais.platform;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface IdempotencyRepository extends JpaRepository<IdempotencyRecord, Long> {
    Optional<IdempotencyRecord> findByActorUserIdAndOperationAndIdempotencyKey(Long actorUserId, String operation, String idempotencyKey);
}
