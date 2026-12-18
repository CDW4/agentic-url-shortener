package com.example.agentic.verify;

import java.nio.file.Path;
import java.util.List;

/**
 * How agents compile and test the generated project. The real implementation runs Gradle;
 * unit tests use a fake so the engine's control flow is tested in seconds.
 */
public interface BuildTool {

    record Result(boolean ok, String output) {}
    record TestReport(int tests, int failures, double lineCoverage, List<String> failed, String output) {}
    record Bug(String type, String className, int priority) {}

    Result compile(Path project);
    TestReport test(Path project);
    /** OpenAPI contract JSON exported by the generated project's contract test. */
    String exportOpenApi(Path project);
    /** SpotBugs + FindSecBugs findings. Throws Unavailable if the tool cannot run. */
    List<Bug> spotbugs(Path project);

    /** Where a build reports what it is doing right now; the orchestrator points it at the running stage. */
    ThreadLocal<java.util.function.Consumer<String>> PROGRESS = ThreadLocal.withInitial(() -> s -> { });

    static void progress(String what) { PROGRESS.get().accept(what); }

    class Unavailable extends RuntimeException {
        public Unavailable(String m) { super(m); }
    }
}
