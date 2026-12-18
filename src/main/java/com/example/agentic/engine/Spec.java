package com.example.agentic.engine;

import java.util.List;
import java.util.Map;

/** The normalized engineering problem produced by the requirements agent. */
public record Spec(String mode, String text, List<String> capabilities, List<String> recipes,
                   List<String> assumptions, List<Map<String, String>> outOfScope,
                   List<String> decisions, List<String> vagueTerms) {

    /** Changes whenever the agreed scope changes; drives re-planning. */
    public String fingerprint() {
        return String.join(",", recipes);
    }
}
