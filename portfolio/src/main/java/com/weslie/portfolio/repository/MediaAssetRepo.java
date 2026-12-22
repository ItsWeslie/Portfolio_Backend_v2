package com.weslie.portfolio.repository;

import com.weslie.portfolio.enums.MediaStatus;
import com.weslie.portfolio.model.MediaAsset;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

public interface MediaAssetRepo extends JpaRepository<MediaAsset, Long> {

    // Check current publication and media type together in a single database snapshot.
    // The visibility flag alone never grants public access to the private store.
    @Query(value = """
            SELECT asset.*
            FROM media_assets asset
            WHERE asset.id = :id
              AND asset.status = 'READY'
              AND asset.content_type IN ('image/jpeg', 'image/png', 'image/gif', 'image/webp', 'application/pdf')
              AND (
                  EXISTS (SELECT 1 FROM certifications c WHERE c.document_id = asset.id)
                  OR (asset.content_type = 'application/pdf' AND EXISTS (
                      SELECT 1 FROM resumes r WHERE r.document_id = asset.id AND r.active
                  ))
                  OR (asset.content_type <> 'application/pdf' AND (
                      EXISTS (SELECT 1 FROM projects p WHERE p.image_id = asset.id AND p.status = 'PUBLISHED')
                      OR EXISTS (
                          SELECT 1 FROM profiles p
                          WHERE p.id = (SELECT MAX(id) FROM profiles) AND p.image_id = asset.id
                      )
                  ))
              )
            """, nativeQuery = true)
    Optional<MediaAsset> findPublicFile(@Param("id") Long id);

    // PostgreSQL foreign keys reject deletion of referenced media, including concurrent assignments.
    // Moving the key into the retry table is part of the same atomic statement.
    @Modifying
    @Transactional
    @Query(value = """
            WITH removed AS (
                DELETE FROM media_assets
                WHERE id = :id AND ((:allowReady AND status = 'READY') OR (status = 'FAILED' AND updated_at <= :cutoff))
                RETURNING id, object_key
            )
            INSERT INTO media_deletions (id, object_key)
            SELECT id, object_key FROM removed
            """, nativeQuery = true)
    int queueDeletion(@Param("id") Long id, @Param("cutoff") Instant cutoff,
                      @Param("allowReady") boolean allowReady);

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
