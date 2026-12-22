package com.palais.platform;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface OrderEventRepository extends JpaRepository<OrderEvent, Long> {
    List<OrderEvent> findByOrderIdOrderBySequenceNumAsc(Long orderId);
    long countByOrderId(Long orderId);
}
