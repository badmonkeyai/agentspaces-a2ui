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
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The open work catalog {@code agentspaces-work}: its own catalog id in this jar, an A2UI 1.0 document of four
 * components (Stepper, Board, Calendar, RichEditor), each closed and naming the actions it runs as A2UI actions, the
 * fields of a step sharing agentspaces-viz's field spec, and the document pinned.
 */
class WorkCatalogTest {

    @Test
    void theWorkCatalogIsItsOwnOnePointZeroCatalog() {
        JsonNode catalog = WorkCatalog.catalog();
        assertThat(catalog.path("catalogId").asText()).isEqualTo(WorkCatalog.ID).isNotEqualTo(VizCatalog.ID);
        assertThat(catalog.path("protocolVersion").asText()).isEqualTo("1.0");
        assertThat(WorkCatalog.componentNames()).containsExactlyElementsOf(WorkCatalog.COMPONENTS);
        assertThat(WorkCatalog.PATTERNS.keySet()).containsExactlyInAnyOrderElementsOf(WorkCatalog.COMPONENTS);
        // every move is a declared A2UI action; Board's move carries {id, fromLane, toLane, position, rev}
        for (String action : List.of("moveAction", "cardAction", "laneAction")) {
            assertThat(catalog.at("/components/Board/properties/" + action + "/$ref").asText()).endsWith("common_types.json#/$defs/Action");
        }
        for (String action : List.of("eventAction", "slotAction", "moveAction", "categoryAction")) {
            assertThat(catalog.at("/components/Calendar/properties/" + action + "/$ref").asText()).endsWith("common_types.json#/$defs/Action");
        }
        assertThat(catalog.at("/components/Calendar/properties/view/enum").toString()).isEqualTo("[\"month\",\"week\",\"day\",\"agenda\"]");
        // a step's fields are agentspaces-viz's field spec: the same eighteen input types as Form
        assertThat(catalog.at("/$defs/FieldSpec")).isEqualTo(VizCatalog.catalog().at("/$defs/FieldSpec"));
        assertThat(catalog.at("/$defs/FieldSpec/properties/type/enum")).hasSize(18);
        assertThat(catalog.at("/components/RichEditor/description").asText()).contains("never HTML");
        assertThat(catalog.toString()).doesNotContain("FlowCanvas");
    }

    @Test
    void theCatalogDocumentIsPinned() throws IOException {
        String json = new ObjectMapper().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).writerWithDefaultPrettyPrinter()
                .writeValueAsString(new ObjectMapper().treeToValue(WorkCatalog.catalog(), Map.class)) + "\n";
        Path golden = Path.of("src/test/resources/golden/work_catalog.json");
        if (!Files.exists(golden)) {
            Files.createDirectories(golden.getParent());
            Files.writeString(golden, json, StandardCharsets.UTF_8);
        }
        assertThat(json).as("the open work catalog is pinned; delete the file to regenerate").isEqualTo(Files.readString(golden, StandardCharsets.UTF_8));
    }
}
