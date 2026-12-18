package com.example.agentic.engine;

import java.util.ArrayList;
import java.util.List;

/** One stage in the workflow graph (requirements, design, impl:&lt;recipe&gt;, tests, ...). */
public class Node {

    public enum State { IDLE, RUNNING, WAITING, DONE, FAILED, STALE }

    final String id;
    final List<String> deps;
    State state = State.IDLE;
    String label = "";
    int attempts;
    String agent = "";
    long startedNanos;
    double seconds;
    /** What a running stage is doing right now, in plain words (e.g. "running the tests"). */
    volatile String detail = "";

    Node(String id, List<String> deps) {
        this.id = id;
        this.deps = new ArrayList<>(deps);
    }

    public String id() { return id; }
    public List<String> deps() { return deps; }
    public State state() { return state; }
    public String label() { return label; }
    public boolean isImpl() { return id.startsWith("impl:"); }
    public String recipeId() { return isImpl() ? id.substring(5) : null; }
}
