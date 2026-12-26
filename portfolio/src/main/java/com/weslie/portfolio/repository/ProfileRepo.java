package com.weslie.portfolio.repository;

import com.weslie.portfolio.model.Profile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProfileRepo extends JpaRepository<Profile, Long> {

    Optional<Profile> findFirstByOrderByIdDesc();
}
