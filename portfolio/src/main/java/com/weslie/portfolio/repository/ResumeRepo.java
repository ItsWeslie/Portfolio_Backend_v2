package com.weslie.portfolio.repository;

import com.weslie.portfolio.model.Resume;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ResumeRepo extends JpaRepository<Resume, Long> {

    Optional<Resume> findByActiveTrue();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Resume r where r.id = :id")
    Optional<Resume> findLocked(@Param("id") Long id);

    // Lock existing versions in the same order for every activation.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Resume r order by r.id")
    List<Resume> lockAll();
}
