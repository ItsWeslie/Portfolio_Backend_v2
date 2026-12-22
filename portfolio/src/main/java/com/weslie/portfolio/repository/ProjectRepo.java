package com.weslie.portfolio.repository;

import com.weslie.portfolio.model.Project;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProjectRepo extends JpaRepository<Project, Long> {

    List<Project> findAllByStatusOrderByDisplayOrderAscIdAsc(String status);

    Optional<Project> findBySlugAndStatus(String slug, String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Project p where p.id = :id")
    Optional<Project> findLocked(@Param("id") Long id);
}
