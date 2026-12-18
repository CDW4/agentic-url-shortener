package com.example.agentic.engine;

import java.util.List;

/** Work items with dependencies, produced by the design agent. Approvals are bound to its hash. */
public record Plan(List<WorkItem> items, List<String> notes, String fromVersion, String version, String hash) {

    public record WorkItem(String recipe, List<String> after) {}
}
