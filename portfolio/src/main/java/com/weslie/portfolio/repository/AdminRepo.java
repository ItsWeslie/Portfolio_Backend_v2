package com.weslie.portfolio.repository;

import com.weslie.portfolio.model.Admin;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AdminRepo extends JpaRepository<Admin, Long> {

    Optional<Admin> findByEmail(String email);

    boolean existsByEmailAndEnabledTrue(String email);
}
