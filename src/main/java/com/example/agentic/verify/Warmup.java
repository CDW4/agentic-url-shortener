package com.example.agentic.verify;

import com.example.agentic.agents.RecipeApplier;
import com.example.agentic.catalog.Catalog;
import com.example.agentic.engine.Workspace;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * The first real build on a machine downloads every library the generated app needs, which can
 * take minutes. When the app starts, build a throwaway copy of the core service in the background,
 * so by the time a person has typed a request and approved the first steps, the libraries are
 * downloaded, Gradle is running and its build cache already holds the core classes.
 */
@Component
public class Warmup {
    private static final Logger log = LoggerFactory.getLogger(Warmup.class);
    private final Catalog catalog;
    private final BuildTool build;
    private final boolean enabled;

    public Warmup(Catalog catalog, BuildTool build, @Value("${agentic.warmup:true}") boolean enabled) {
        this.catalog = catalog;
        this.build = build;
        this.enabled = enabled;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!enabled || !(build instanceof GradleBuildTool gradle)) return;
        Thread t = new Thread(() -> run(gradle), "build-warmup");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private void run(GradleBuildTool gradle) {
        Path dir = null;
        try {
            dir = Files.createTempDirectory("agentic-warmup-");
            Workspace ws = new Workspace(dir.resolve("ws"));
            ws.init();
            for (String id : List.of("core_scaffold", "core_domain", "core_storage", "core_api")) {
                RecipeApplier.apply(RecipeApplier.plan(catalog.recipe(id), ws), ws);
            }
            long t0 = System.nanoTime();
            BuildTool.Result r = gradle.warm(ws.root());
            log.info("Build warm-up {} in {} s", r.ok() ? "done" : "finished with problems", (System.nanoTime() - t0) / 1_000_000_000);
        } catch (Exception e) {
            log.info("Build warm-up skipped: {}", e.getMessage());
        } finally {
            if (dir != null) Workspace.delete(dir);
        }
    }
}
