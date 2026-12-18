package com.example.shortener.web;

import com.example.shortener.service.Link;
import com.example.shortener.service.LinkService;
import com.example.shortener.service.LinkStats;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Management API for links. Writes and analytics require an API key (see ApiKeyFilter). */
@RestController
@RequestMapping("/api/v1/links")
public class LinkController {

    private final LinkService service;

    public LinkController(LinkService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<LinkResponse> create(@Valid @RequestBody CreateLinkRequest body) {
        Link link = service.shorten(body.url(), body.customAlias());
        return ResponseEntity.created(URI.create("/api/v1/links/" + link.code())).body(toResponse(link));
    }

    @GetMapping("/{code}")
    public LinkResponse get(@PathVariable String code) {
        return toResponse(service.resolve(code));
    }

    @GetMapping("/{code}/stats")
    public LinkStatsResponse stats(@PathVariable String code) {
        LinkStats stats = service.stats(code, 30);
        return new LinkStatsResponse(
                stats.link().code(),
                stats.totalClicks(),
                stats.daily().stream().map(d -> new LinkStatsResponse.DailyClicks(d.date(), d.clicks())).toList(),
                stats.topReferrers().stream()
                        .map(r -> new LinkStatsResponse.ReferrerClicks(r.referrer(), r.clicks()))
                        .toList());
    }

    @DeleteMapping("/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String code) {
        service.delete(code);
    }

    private LinkResponse toResponse(Link link) {
        return new LinkResponse(
                link.code(),
                service.shortUrl(link),
                link.targetUrl(),
                link.custom(),
                link.createdAt());
    }
}
