package com.example.agentic.catalog;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Loads the versioned catalogue: knowledge, recipes and the governance policy. */
@Component
public class Catalog {

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory())
            .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private final Knowledge knowledge;
    private final Map<String, Recipe> recipes = new TreeMap<>();
    private final JsonNode policy;
    private final String policyText;

    public Catalog(@Value("${agentic.catalog:catalog}") String dir) throws IOException {
        Path root = Path.of(dir).toAbsolutePath();
        knowledge = YAML.readValue(root.resolve("knowledge.yaml").toFile(), Knowledge.class);
        policyText = Files.readString(root.resolve("policy.yaml")).replace("\r\n", "\n");
        policy = YAML.readTree(policyText);
        try (Stream<Path> s = Files.list(root.resolve("recipes"))) {
            for (Path d : s.filter(Files::isDirectory).toList()) {
                Recipe r = YAML.readValue(d.resolve("recipe.yaml").toFile(), Recipe.class).withDir(d);
                recipes.put(r.id(), r);
            }
        }
    }

    public Knowledge knowledge() { return knowledge; }
    public Map<String, Recipe> recipes() { return recipes; }
    public Recipe recipe(String id) { return recipes.get(id); }
    public JsonNode policy() { return policy; }
    public String policyText() { return policyText; }
}
