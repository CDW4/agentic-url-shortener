package com.example.agentic.engine;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Fault injection for demos and tests, so the reliability controls can be seen working:
 * transient (tests fail once, then pass on retry), unavailable (SpotBugs is down, the fallback
 * scanner takes over), bad_change (a change breaks a test; rollback and redo) and
 * bad_change_twice (it breaks again; terminal rollback and safe stop).
 */
public class Faults {

    public final AtomicInteger transientTests = new AtomicInteger();
    public final AtomicInteger badChanges = new AtomicInteger();
    public final boolean securityToolDown;

    public Faults(List<String> names) {
        List<String> n = names == null ? List.of() : names;
        if (n.contains("transient")) transientTests.set(1);
        if (n.contains("bad_change")) badChanges.set(1);
        if (n.contains("bad_change_twice")) badChanges.set(2);
        securityToolDown = n.contains("unavailable");
    }

    public String describe() {
        return "transient=" + transientTests.get() + " bad_change=" + badChanges.get() + " security_tool_down=" + securityToolDown;
    }
}
