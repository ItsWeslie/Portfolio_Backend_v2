package com.weslie.portfolio.repository;

import com.weslie.portfolio.model.SocialLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SocialLinkRepo extends JpaRepository<SocialLink, Long> {

    List<SocialLink> findAllByProfile_IdOrderByDisplayOrderAscIdAsc(Long profileId);
}
