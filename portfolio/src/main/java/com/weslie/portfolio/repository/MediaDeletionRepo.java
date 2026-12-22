package com.weslie.portfolio.repository;

import com.weslie.portfolio.model.MediaDeletion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

public interface MediaDeletionRepo extends JpaRepository<MediaDeletion, Long> {

    @Modifying
    @Transactional
    @Query("delete from MediaDeletion task where task.id = :id")
    int finish(@Param("id") Long id);

    @Query(value = """
            SELECT id FROM (
                SELECT id FROM media_deletions
                UNION ALL
                SELECT id FROM media_assets WHERE status = 'FAILED' AND updated_at <= :cutoff
            ) candidates
            ORDER BY id
            LIMIT :limit
            """, nativeQuery = true)
    List<Long> cleanupIds(@Param("cutoff") Instant cutoff, @Param("limit") int limit);
}
