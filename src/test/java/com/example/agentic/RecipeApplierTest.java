package com.example.agentic;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.agentic.agents.RecipeApplier;
import com.example.agentic.catalog.Catalog;
import com.example.agentic.engine.Workspace;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RecipeApplierTest {

    /** A Windows checkout can give every file CRLF line endings; edits must still find their anchors. */
    @Test
    void editsStillApplyWhenFilesHaveWindowsLineEndings(@TempDir Path dir) throws Exception {
        Catalog catalog = new Catalog("catalog");
        Workspace ws = new Workspace(dir.resolve("ws"));
        ws.init();
        for (String id : List.of("core_scaffold", "core_domain", "core_storage", "core_api")) {
            RecipeApplier.apply(RecipeApplier.plan(catalog.recipe(id), ws), ws);
        }
        ws.files().forEach((path, text) -> ws.write(path, text.replace("\r\n", "\n").replace("\n", "\r\n")));
        String support = "src/test/java/com/example/shortener/support/ApiTestSupport.java";
        assertThat(ws.read(support)).contains("\r\n");

        RecipeApplier.apply(RecipeApplier.plan(catalog.recipe("rate_limiting"), ws), ws);

        assertThat(ws.read(support)).contains("\"shortener.rate-limit.enabled=false\"");
    }
}
