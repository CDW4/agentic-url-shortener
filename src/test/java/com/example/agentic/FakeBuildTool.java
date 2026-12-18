package com.example.agentic;

import com.example.agentic.verify.BuildTool;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Stands in for Gradle so engine tests run in seconds. A planted failing test makes "tests" fail. */
public class FakeBuildTool implements BuildTool {

    @Override
    public Result compile(Path project) {
        return new Result(true, "");
    }

    @Override
    public TestReport test(Path project) {
        boolean broken = Files.exists(project.resolve("src/test/java/com/example/shortener/ChaosRegressionTest.java"));
        return broken ? new TestReport(100, 1, 90, List.of("ChaosRegressionTest"), "")
                : new TestReport(100, 0, 90, List.of(), "");
    }

    /** Builds a minimal OpenAPI document from the controllers' mapping annotations. */
    @Override
    public String exportOpenApi(Path project) {
        TreeMap<String, TreeMap<String, String>> paths = new TreeMap<>();
        Pattern base = Pattern.compile("@RequestMapping\\(\"([^\"]*)\"\\)");
        Pattern route = Pattern.compile("@(Get|Post|Put|Patch|Delete)Mapping(?:\\((?:value\\s*=\\s*|path\\s*=\\s*)?\"([^\"]*)\")?");
        try (Stream<Path> s = Files.walk(project.resolve("src/main/java"))) {
            for (Path f : s.filter(p -> p.toString().endsWith(".java")).toList()) {
                String code = Files.readString(f);
                Matcher b = base.matcher(code);
                String prefix = b.find() ? b.group(1) : "";
                Matcher m = route.matcher(code);
                while (m.find()) {
                    String path = (prefix + (m.group(2) == null ? "" : m.group(2))).replaceAll("\\{(\\w+):[^}]*}", "{$1}");
                    paths.computeIfAbsent(path.isEmpty() ? "/" : path, k -> new TreeMap<>()).put(m.group(1).toLowerCase(), "{}");
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        StringBuilder json = new StringBuilder("{\"openapi\":\"3.0.1\",\"paths\":{");
        paths.forEach((p, ops) -> {
            json.append('"').append(p).append("\":{");
            ops.forEach((m, v) -> json.append('"').append(m).append("\":").append(v).append(','));
            json.setLength(json.length() - 1);
            json.append("},");
        });
        if (!paths.isEmpty()) json.setLength(json.length() - 1);
        return json.append("}}").toString();
    }

    @Override
    public List<Bug> spotbugs(Path project) {
        return List.of();
    }
}
