package com.palais.repository;

import com.palais.entity.Restaurant;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface RestaurantRepository extends JpaRepository<Restaurant, Long> {
    Optional<Restaurant> findByPublicId(String publicId);
    List<Restaurant> findByNameContainingIgnoreCaseOrCuisinesContainingIgnoreCase(String name, String cuisines);
    List<Restaurant> findByActiveTrue();
}
