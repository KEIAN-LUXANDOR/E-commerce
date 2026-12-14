package com.keianluxandor.backend.banner;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BannerRepository extends JpaRepository<Banner, UUID> {

    @Query("SELECT b FROM Banner b WHERE b.active = true AND b.startsAt <= :now AND b.endsAt > :now "
            + "ORDER BY b.sortOrder, b.startsAt DESC")
    List<Banner> findLive(@Param("now") Instant now);

    List<Banner> findAllByOrderBySortOrderAscStartsAtDesc();
}
