package com.example.shortener.persistence;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClickRepository extends JpaRepository<ClickEntity, Long> {

    long countByLinkId(Long linkId);

    @Query("select c.clickedAt from ClickEntity c where c.linkId = :linkId and c.clickedAt >= :since")
    List<Instant> findClickTimesSince(@Param("linkId") Long linkId, @Param("since") Instant since);

    @Query("""
            select new com.example.shortener.persistence.ReferrerCount(coalesce(c.referrer, '(direct)'), count(c))
            from ClickEntity c
            where c.linkId = :linkId
            group by coalesce(c.referrer, '(direct)')
            order by count(c) desc, coalesce(c.referrer, '(direct)')
            """)
    List<ReferrerCount> topReferrers(@Param("linkId") Long linkId, Limit limit);
}
