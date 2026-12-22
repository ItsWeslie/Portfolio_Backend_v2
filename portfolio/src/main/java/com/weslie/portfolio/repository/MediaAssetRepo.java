package com.weslie.portfolio.repository;

import com.weslie.portfolio.enums.MediaStatus;
import com.weslie.portfolio.enums.MediaVisibility;
import com.weslie.portfolio.model.MediaAsset;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

public interface MediaAssetRepo extends JpaRepository<MediaAsset, Long> {

    Optional<MediaAsset> findByIdAndStatusAndVisibility(Long id, MediaStatus status, MediaVisibility visibility);

    @Modifying
    @Transactional
    @Query("""
            update MediaAsset asset
            set asset.status = :status, asset.updatedAt = :updatedAt
            where asset.id = :id and asset.status = :expected
            """)
    int transition(@Param("id") Long id, @Param("expected") MediaStatus expected,
                   @Param("status") MediaStatus status, @Param("updatedAt") Instant updatedAt);
}
