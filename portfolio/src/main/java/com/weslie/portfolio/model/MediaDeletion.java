package com.weslie.portfolio.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "media_deletions")
@Getter
@NoArgsConstructor
public class MediaDeletion {

    @Id
    private Long id;

    @Column(name = "object_key", nullable = false, unique = true, length = 1024)
    private String objectKey;

    @Column(name = "queued_at", nullable = false)
    private Instant queuedAt;
}
