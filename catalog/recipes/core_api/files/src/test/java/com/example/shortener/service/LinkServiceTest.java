package com.example.shortener.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.shortener.config.ShortenerProperties;
import com.example.shortener.domain.AliasUnavailableException;
import com.example.shortener.domain.CodeSpaceExhaustedException;
import com.example.shortener.domain.InvalidUrlException;
import com.example.shortener.domain.LinkNotFoundException;
import com.example.shortener.persistence.ClickRepository;
import com.example.shortener.persistence.LinkEntity;
import com.example.shortener.persistence.LinkRepository;
import com.example.shortener.support.MutableClock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

class LinkServiceTest {

    private final LinkRepository links = mock(LinkRepository.class);
    private final ClickRepository clicks = mock(ClickRepository.class);
    private final ShortenerProperties properties =
            new ShortenerProperties("http://sho.rt", List.of("k"), 7, 2048, 60, 100, "salt", 3);
    private final MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
    private final Deque<String> codes = new ArrayDeque<>();
    private LinkCache cache;
    private LinkService service;

    @BeforeEach
    void setUp() {
        cache = new LinkCache(properties);
        service = new LinkService(links, clicks, properties, clock, length -> codes.pop(),
                new VisitorHasher(properties), cache);
    }

    private static LinkEntity withId(LinkEntity entity) {
        ReflectionTestUtils.setField(entity, "id", 1L);
        return entity;
    }

    @Test
    void retriesOnCodeCollision() {
        codes.addAll(List.of("same001", "uniq001"));
        when(links.saveAndFlush(any()))
                .thenThrow(new DataIntegrityViolationException("dup"))
                .thenAnswer(inv -> withId(inv.getArgument(0)));
        assertThat(service.shorten("https://a.example", null).code()).isEqualTo("uniq001");
    }

    @Test
    void collisionRetryIsBounded() {
        codes.addAll(List.of("c000001", "c000002", "c000003"));
        when(links.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("dup"));
        assertThatThrownBy(() -> service.shorten("https://a.example", null))
                .isInstanceOf(CodeSpaceExhaustedException.class);
        verify(links, times(3)).saveAndFlush(any());
    }

    @Test
    void takenAliasIsAConflict() {
        when(links.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("dup"));
        assertThatThrownBy(() -> service.shorten("https://a.example", "promo"))
                .isInstanceOf(AliasUnavailableException.class);
    }

    @Test
    void rejectsLinksBackToItself() {
        assertThatThrownBy(() -> service.shorten("http://sho.rt/abc", null)).isInstanceOf(InvalidUrlException.class);
    }

    @Test
    void resolveUsesTheCache() {
        when(links.findByCodeAndDeletedAtIsNull("abc1234"))
                .thenReturn(Optional.of(withId(new LinkEntity("abc1234", "https://a.example", false, clock.instant()))));
        service.resolve("abc1234");
        service.resolve("abc1234");
        verify(links, times(1)).findByCodeAndDeletedAtIsNull("abc1234");
        assertThat(cache.stats().hitCount()).isEqualTo(1);
    }

    @Test
    void malformedCodesNeverReachTheDatabase() {
        assertThatThrownBy(() -> service.resolve("../etc")).isInstanceOf(LinkNotFoundException.class);
        verify(links, times(0)).findByCodeAndDeletedAtIsNull(any());
    }

    @Test
    void clickRecordingIsBestEffort() {
        when(clicks.save(any())).thenThrow(new IllegalStateException("db down"));
        Link link = new Link(1L, "abc1234", "https://a.example", false, clock.instant());
        assertThat(service.recordClick(link, new ClickContext(null, "Mozilla/5.0", "1.2.3.4"))).isFalse();
    }

    @Test
    void deletingUnknownLinkIsNotFound() {
        when(links.findByCodeAndDeletedAtIsNull("abc1234")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.delete("abc1234")).isInstanceOf(LinkNotFoundException.class);
    }
}
