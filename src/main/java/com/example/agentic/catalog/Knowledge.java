package com.example.agentic.catalog;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Domain knowledge from catalog/knowledge.yaml: which phrases map to which reviewed
 * capability, which phrases are ambiguous, and which words are too vague to build from.
 */
public record Knowledge(LinkedHashMap<String, Capability> capabilities, List<Ambiguity> ambiguities, List<String> vagueTerms) {

    public record Capability(String title, List<String> recipes, List<String> triggers, boolean greenfieldOnly, boolean brownfieldOnly) {}

    public record Ambiguity(String id, List<String> triggers, String question, List<Option> options,
                            @JsonProperty("default") String defaultOption, Boolean blocking) {
        public boolean isBlocking() { return blocking == null || blocking; }

        public Option option(String optionId) {
            return options.stream().filter(o -> o.id().equals(optionId)).findFirst().orElse(null);
        }
    }

    public record Option(String id, String label, List<String> capabilities, String deferred, String risk) {
        public List<String> capabilities() { return capabilities == null ? List.of() : capabilities; }
    }
}
