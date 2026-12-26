package com.weslie.portfolio.repository;

import com.weslie.portfolio.model.Technology;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TechnologyRepo extends JpaRepository<Technology, Long> {}
