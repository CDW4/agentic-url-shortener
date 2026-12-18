package com.example.agentic.verify;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Runs Gradle in an isolated copy of the generated project and parses its reports. */
@Component
public class GradleBuildTool implements BuildTool {

    private static final Pattern ATTR = Pattern.compile("(\\w+)=\"([^\"]*)\"");

    @Override
    public Result compile(Path project) {
        return gradle(project, "compileJava", "compileTestJava");
    }

    @Override
    public TestReport test(Path project) {
        Result r = gradle(project, "test", "jacocoTestReport", "--continue");
        int tests = 0, failures = 0;
        List<String> failed = new ArrayList<>();
        Path results = project.resolve("build/test-results/test");
        if (Files.isDirectory(results)) {
            try (Stream<Path> s = Files.list(results)) {
                for (Path x : s.filter(p -> p.toString().endsWith(".xml")).toList()) {
                    String xml = Files.readString(x);
                    Matcher suite = Pattern.compile("<testsuite ([^>]*)>").matcher(xml);
                    if (suite.find()) {
                        tests += attr(suite.group(1), "tests");
                        int f = attr(suite.group(1), "failures") + attr(suite.group(1), "errors");
                        failures += f;
                        if (f > 0) failed.add(x.getFileName().toString().replace("TEST-", "").replace(".xml", ""));
                    }
                }
            } catch (IOException e) {
                return new TestReport(0, 1, 0, List.of("unreadable test results"), r.output());
            }
        }
        if (tests == 0 && !r.ok()) return new TestReport(0, 1, 0, List.of("build failed"), r.output());
        return new TestReport(tests, failures, coverage(project), failed, r.output());
    }

    @Override
    public String exportOpenApi(Path project) {
        Result r = gradle(project, "test", "--tests", "*OpenApiContractTest");
        Path out = project.resolve("build/openapi.json");
        try {
            if (!r.ok() || !Files.exists(out)) throw new IllegalStateException("OpenAPI export failed:\n" + tail(r.output()));
            return Files.readString(out);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public List<Bug> spotbugs(Path project) {
        Result r = gradle(project, "spotbugsMain");
        Path xml = project.resolve("build/reports/spotbugs/main.xml");
        if (!Files.exists(xml)) throw new Unavailable("SpotBugs produced no report:\n" + tail(r.output()));
        List<Bug> bugs = new ArrayList<>();
        try {
            Matcher m = Pattern.compile("<BugInstance ([^>]*)>\\s*<Class classname=\"([^\"]+)\"").matcher(Files.readString(xml));
            while (m.find()) {
                String attrs = m.group(1);
                bugs.add(new Bug(text(attrs, "type"), m.group(2), attr(attrs, "priority")));
            }
        } catch (IOException e) {
            throw new Unavailable(e.getMessage());
        }
        return bugs;
    }

    private static double coverage(Path project) {
        Path xml = project.resolve("build/reports/jacoco/test/jacocoTestReport.xml");
        try {
            String s = Files.readString(xml);
            // the report-level LINE counter is the last one in the file
            Matcher m = Pattern.compile("<counter type=\"LINE\" missed=\"(\\d+)\" covered=\"(\\d+)\"/>").matcher(s);
            double missed = 0, covered = 0;
            while (m.find()) { missed = Double.parseDouble(m.group(1)); covered = Double.parseDouble(m.group(2)); }
            return covered + missed == 0 ? 0 : Math.round(1000 * covered / (covered + missed)) / 10.0;
        } catch (IOException e) {
            return 0;
        }
    }

    /** Downloads the generated app's libraries, starts Gradle and fills the build cache. */
    public Result warm(Path project) {
        return gradle(project, "test", "--tests", "*RandomCodeGeneratorTest", "spotbugsMain");
    }

    /** $GRADLE if set, else this project's own wrapper (so only Java is needed), else gradle on the PATH. */
    static final String GRADLE = resolveGradle();

    private static String resolveGradle() {
        String fromEnv = System.getenv("GRADLE");
        if (fromEnv != null && !fromEnv.isBlank()) return fromEnv;
        boolean windows = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");
        Path wrapper = Path.of(windows ? "gradlew.bat" : "gradlew").toAbsolutePath();
        return java.nio.file.Files.isRegularFile(wrapper) ? wrapper.toString() : "gradle";
    }

    private static Result gradle(Path project, String... tasks) {
        List<String> cmd = new ArrayList<>(List.of(GRADLE));
        cmd.addAll(List.of(tasks));
        cmd.addAll(List.of("--console=plain", "--warning-mode=none", "--build-cache"));
        Path log = null;
        Process p = null;
        try {
            // Output goes to a file so waiting stays interruptible: a person's stop cancels the build.
            log = Files.createTempFile("gradle-", ".log");
            p = new ProcessBuilder(cmd).directory(project.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
            BuildTool.progress("starting Gradle");
            long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(15);
            while (!p.waitFor(1, TimeUnit.SECONDS)) {
                if (System.nanoTime() > deadline) {
                    kill(p);
                    return new Result(false, "gradle timed out");
                }
                BuildTool.progress(step(log));
            }
            return new Result(p.exitValue() == 0, Files.readString(log, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new Unavailable("Gradle could not start: " + e.getMessage());
        } catch (InterruptedException e) {
            if (p != null) kill(p);
            Thread.currentThread().interrupt();
            return new Result(false, "stopped");
        } finally {
            if (log != null) try { Files.deleteIfExists(log); } catch (IOException ignored) { }
        }
    }

    /** Gradle's latest "> Task :name" line, in plain words. */
    static String step(Path log) {
        String tail;
        try (java.io.RandomAccessFile f = new java.io.RandomAccessFile(log.toFile(), "r")) {
            long from = Math.max(0, f.length() - 8192);
            byte[] b = new byte[(int) (f.length() - from)];
            f.seek(from);
            f.readFully(b);
            tail = new String(b, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "working";
        }
        int i = tail.lastIndexOf("> Task :");
        if (i < 0) return "starting Gradle (the first time also downloads libraries)";
        String task = tail.substring(i + 8).split("[\\s]", 2)[0];
        return switch (task) {
            case "compileJava" -> "compiling the code";
            case "compileTestJava" -> "compiling the tests";
            case "processResources", "processTestResources", "classes", "testClasses" -> "preparing files";
            case "test" -> "running the tests";
            case "jacocoTestReport" -> "measuring test coverage";
            case "spotbugsMain" -> "scanning for security bugs";
            default -> "Gradle: " + task;
        };
    }

    private static void kill(Process p) {
        p.descendants().forEach(ProcessHandle::destroyForcibly);
        p.destroyForcibly();
    }

    private static int attr(String attrs, String name) {
        String v = text(attrs, name);
        return v.isEmpty() ? 0 : Integer.parseInt(v);
    }

    private static String text(String attrs, String name) {
        Matcher m = ATTR.matcher(attrs);
        while (m.find()) if (m.group(1).equals(name)) return m.group(2);
        return "";
    }

    static String tail(String s) {
        return s.length() > 3000 ? s.substring(s.length() - 3000) : s;
    }
}
