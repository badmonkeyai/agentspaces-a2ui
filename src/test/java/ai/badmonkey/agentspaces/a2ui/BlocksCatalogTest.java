/*
 * Copyright 2026 Bad Monkey, Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package ai.badmonkey.agentspaces.a2ui;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The open blocks catalog: its five components, the fences each draws, and a Chat's blocks naming exactly those. */
class BlocksCatalogTest {

    @Test
    void theCatalogNamesItsComponentsAndTheFencesEachDraws() {
        JsonNode c = BlocksCatalog.catalog();
        assertThat(c.path("catalogId").asText()).isEqualTo(BlocksCatalog.ID);
        assertThat(BlocksCatalog.componentNames()).containsExactlyElementsOf(BlocksCatalog.COMPONENTS);
        // image draws a file of the app's, and a2ui a host-compiled screen (an agent's Express block): neither is a component here
        List<String> fences = new ArrayList<>(List.of("code", "image", "a2ui"));
        for (String name : BlocksCatalog.COMPONENTS) {
            JsonNode comp = c.path("components").path(name);
            assertThat(comp.path("description").asText()).as(name).contains("draws");
            assertThat(comp.path("properties").path("source").path("type").asText()).as(name).isEqualTo("string");
            comp.path("fences").forEach(f -> { if (!"*".equals(f.asText())) fences.add(f.asText()); });
        }
        assertThat(fences).containsExactlyInAnyOrderElementsOf(BlocksCatalog.FENCES);
        JsonNode blocks = WidgetsCatalog.catalog().path("components").path("Chat").path("properties").path("blocks").path("items").path("enum");
        List<String> chat = new ArrayList<>();
        blocks.forEach(b -> chat.add(b.asText()));
        assertThat(chat).containsExactlyElementsOf(BlocksCatalog.FENCES);
    }

    @Test
    void theCatalogDocumentIsPinned() throws IOException {
        String json = new ObjectMapper().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).writerWithDefaultPrettyPrinter()
                .writeValueAsString(new ObjectMapper().treeToValue(BlocksCatalog.catalog(), Map.class)) + "\n";
        Path golden = Path.of("src/test/resources/golden/blocks_catalog.json");
        if (!Files.exists(golden)) {
            Files.createDirectories(golden.getParent());
            Files.writeString(golden, json, StandardCharsets.UTF_8);
        }
        assertThat(json).as("the open blocks catalog is pinned; delete the file to regenerate").isEqualTo(Files.readString(golden, StandardCharsets.UTF_8));
    }
}
