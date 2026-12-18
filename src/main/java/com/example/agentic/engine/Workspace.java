package com.example.agentic.engine;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * The generated project: a git repository with one commit per agent action. Checkpoints are
 * git tags, so rollback is "git reset --hard &lt;tag&gt;". All methods are synchronized because
 * parallel agents share one repository.
 */
public class Workspace {

    private final Path root;

    public Workspace(Path root) {
        this.root = root;
    }

    public Path root() { return root; }

    public synchronized void init() {
        try {
            Files.createDirectories(root);
            Files.writeString(root.resolve(".gitignore"), "build/\n.gradle/\ndata/\nlogs/\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        git("init", "-q", "-b", "main");
        git("config", "core.autocrlf", "false"); // keep LF on Windows too, so recipe anchors match after a rollback
        git("add", "-A");
        git("-c", "user.name=orchestrator", "-c", "user.email=orchestrator@agents.local", "commit", "-q", "-m", "workspace created");
    }

    public synchronized String read(String rel) {
        Path p = root.resolve(rel);
        try {
            return Files.isRegularFile(p) ? Files.readString(p) : null;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public synchronized void write(String rel, String content) {
        Path p = root.resolve(rel).normalize();
        if (!p.startsWith(root)) throw new IllegalArgumentException("path escapes the workspace: " + rel);
        try {
            Files.createDirectories(p.getParent());
            Files.writeString(p, content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public synchronized boolean exists(String rel) { return Files.isRegularFile(root.resolve(rel)); }

    /** All tracked source files (relative path to content), for scans and analysis. */
    public synchronized Map<String, String> files() {
        Map<String, String> out = new LinkedHashMap<>();
        try (Stream<Path> s = Files.walk(root)) {
            for (Path p : s.filter(Files::isRegularFile).sorted().toList()) {
                String rel = root.relativize(p).toString().replace('\\', '/');
                if (rel.startsWith(".git/") || rel.startsWith("build/") || rel.startsWith(".gradle/")) continue;
                out.put(rel, Files.readString(p, StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out;
    }

    public synchronized String commit(String actor, String message) {
        git("add", "-A");
        git("-c", "user.name=" + actor, "-c", "user.email=" + actor + "@agents.local", "commit", "-q", "--allow-empty", "-m", message);
        return git("rev-parse", "--short", "HEAD").trim();
    }

    public synchronized void tag(String name) { git("tag", "-f", name); }
    public synchronized boolean hasTag(String name) { return !git("tag", "-l", name).isBlank(); }
    public synchronized void resetTo(String ref) { git("reset", "-q", "--hard", ref); git("clean", "-q", "-fd"); }
    public synchronized String show(String ref, String rel) {
        try {
            return git("show", ref + ":" + rel);
        } catch (IllegalStateException e) {
            return null;
        }
    }
    public synchronized String log() { return git("log", "--oneline", "--decorate"); }

    /** Copies the project (without .git and build output) so Gradle runs in isolation. */
    public synchronized Path snapshot() {
        try {
            Path tmp = Files.createTempDirectory("ws-");
            for (var f : files().entrySet()) {
                Path p = tmp.resolve(f.getKey());
                Files.createDirectories(p.getParent());
                Files.writeString(p, f.getValue());
            }
            return tmp;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static void delete(Path dir) {
        try (Stream<Path> s = Files.walk(dir)) {
            s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException ignored) {
            // best effort clean-up of a temp copy
        }
    }

    private String git(String... args) {
        List<String> cmd = new ArrayList<>(List.of("git", "-C", root.toString()));
        cmd.addAll(List.of(args));
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!p.waitFor(60, TimeUnit.SECONDS) || p.exitValue() != 0) {
                throw new IllegalStateException("git " + String.join(" ", args) + " failed: " + out);
            }
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
