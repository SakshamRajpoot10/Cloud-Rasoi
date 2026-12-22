package com.palais.repository;

import com.palais.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);
    Optional<User> findByEmailIgnoreCase(String email);
    Optional<User> findByPublicId(String publicId);
    boolean existsByUsername(String username);
    boolean existsByEmailIgnoreCase(String email);
}
