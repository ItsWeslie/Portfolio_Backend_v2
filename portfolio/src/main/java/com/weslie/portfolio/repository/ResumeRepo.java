package com.weslie.portfolio.repository;

import com.weslie.portfolio.model.Resume;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResumeRepo extends JpaRepository<Resume, Long> {}
