package com.example.shortener.web;

import com.example.shortener.service.ClickContext;
import com.example.shortener.service.Link;
import com.example.shortener.service.LinkService;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RedirectController {

    private final LinkService service;

    public RedirectController(LinkService service) {
        this.service = service;
    }

    /**
     * 302, not 301: browsers cache 301s indefinitely, which would hide later clicks from
     * analytics and keep deleted links working. Targets were validated as http(s) when the
     * link was created, so this is not an open redirect.
     */
    @GetMapping("/{code:[A-Za-z0-9_-]+}")
    public ResponseEntity<Void> follow(@PathVariable String code, HttpServletRequest request) {
        Link link = service.resolve(code);
        service.recordClick(link, new ClickContext(
                request.getHeader(HttpHeaders.REFERER),
                request.getHeader(HttpHeaders.USER_AGENT),
                request.getRemoteAddr()));
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(link.targetUrl()))
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=0")
                .build();
    }
}
