package com.example.agentic.policy;

/** A security, secret or compliance finding from a scan. */
public record Finding(String rule, String severity, String path, int line, String message, boolean accepted) {}
