package com.example.shortener.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;

/** Runs the real Flyway migrations, so it also proves the schema matches the entities. */
@DataJpaTest
class LinkRepositoryTest {

    private static final Instant T0 = Instant.parse("2026-01-01T12:00:00Z");

    @Autowired
    private LinkRepository links;

    @Autowired
    private ClickRepository clicks;

    @Test
    void savesAndFindsLiveLinks() {
        LinkEntity saved = links.saveAndFlush(new LinkEntity("abc1234", "https://example.com", false, T0));
        assertThat(saved.getId()).isNotNull();
        assertThat(links.findByCodeAndDeletedAtIsNull("abc1234")).get()
                .extracting(LinkEntity::getTargetUrl).isEqualTo("https://example.com");
    }

    @Test
    void duplicateCodesAreRejectedByTheDatabase() {
        links.saveAndFlush(new LinkEntity("dup0001", "https://a.example", false, T0));
        assertThatThrownBy(() -> links.saveAndFlush(new LinkEntity("dup0001", "https://b.example", false, T0)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void softDeletedLinksAreHidden() {
        LinkEntity link = links.saveAndFlush(new LinkEntity("gone001", "https://example.com", false, T0));
        link.markDeleted(T0);
        links.saveAndFlush(link);
        assertThat(links.findByCodeAndDeletedAtIsNull("gone001")).isEmpty();
    }

    @Test
    void clickQueries() {
        Long id = links.saveAndFlush(new LinkEntity("stat001", "https://example.com", false, T0)).getId();
        clicks.save(new ClickEntity(id, T0, "https://news.example", "ua", "v1"));
        clicks.save(new ClickEntity(id, T0, null, "ua", "v1"));
        clicks.save(new ClickEntity(id, T0.plus(Duration.ofDays(1)), "https://news.example", "ua", "v2"));
        clicks.flush();

        assertThat(clicks.countByLinkId(id)).isEqualTo(3);
        assertThat(clicks.findClickTimesSince(id, T0.plusSeconds(1))).hasSize(1);
        assertThat(clicks.topReferrers(id, Limit.of(5)))
                .containsExactly(new ReferrerCount("https://news.example", 2), new ReferrerCount("(direct)", 1));
    }
}
