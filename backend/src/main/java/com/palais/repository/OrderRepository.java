package com.palais.repository;

import com.palais.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {
    Optional<Order> findByPublicId(String publicId);
    Optional<Order> findByQuoteId(String quoteId);
    List<Order> findByUserIdOrderByCreatedAtDesc(Long userId);
    List<Order> findByKitchenPublicIdOrderByCreatedAtDesc(String kitchenPublicId);
    List<Order> findByAssignedRiderIdOrderByCreatedAtDesc(Long assignedRiderId);
    List<Order> findAllByOrderByCreatedAtDesc();
}
