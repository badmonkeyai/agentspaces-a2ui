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
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The open catalogs against A2UI 1.0 and JSON Schema 2020-12, all four at once:
 * <ul>
 *   <li>each is a 1.0 catalog definition with its own id and protocol version;</li>
 *   <li>component, function and property names are identifiers in the sense of Unicode UAX #31 (the 1.0 envelope keys
 *       {@code @catalogId}, {@code @accessibility}, {@code @metadata}, {@code @checks}, {@code @call} keep their {@code @});</li>
 *   <li>every component declares {@code @catalogId} and {@code @accessibility}, so a page may mix catalogs and name its
 *       accessible text on any component;</li>
 *   <li>a client function is called with {@code functionCall}'s shape ({@code @call} and closed {@code args});</li>
 *   <li>the documents use 2020-12 keywords only: {@code $defs} (never {@code definitions}), {@code prefixItems} (never an
 *       array {@code items} or {@code additionalItems}), {@code dependentRequired} or {@code dependentSchemas} (never
 *       {@code dependencies}), and numeric exclusive bounds;</li>
 *   <li>the visualisation catalog's document is pinned, as the other three are.</li>
 * </ul>
 */
class CatalogConformanceTest {

    static final List<String> ENVELOPE = List.of("@catalogId", "@accessibility", "@metadata", "@checks", "@call", "@path");

    static List<JsonNode> catalogs() {
        return List.of(VizCatalog.catalog(), WidgetsCatalog.catalog(), BlocksCatalog.catalog(), WorkCatalog.catalog());
    }

    /** An identifier as UAX #31 defines its default syntax: an ID_Start, then ID_Continue code points. */
    static boolean identifier(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        int first = name.codePointAt(0);
        if (!Character.isUnicodeIdentifierStart(first) && first != '_') {
            return false;
        }
        return name.codePoints().skip(1).allMatch(c -> Character.isUnicodeIdentifierPart(c) && !Character.isIdentifierIgnorable(c));
    }

    @Test
    void everyCatalogIsAOnePointZeroDefinitionWithItsOwnId() {
        List<String> ids = new ArrayList<>();
        for (JsonNode c : catalogs()) {
            assertThat(c.path("$schema").asText()).isEqualTo("https://a2ui.org/specification/v1_0/catalog_definition.json");
            assertThat(c.path("protocolVersion").asText()).isEqualTo("1.0");
            ids.add(c.path("catalogId").asText());
        }
        assertThat(ids).doesNotHaveDuplicates().containsExactly(VizCatalog.ID, WidgetsCatalog.ID, BlocksCatalog.ID, WorkCatalog.ID);
    }

    @Test
    void componentFunctionAndPropertyNamesAreUax31Identifiers() {
        assertThat(identifier("DataTable")).isTrue();
        assertThat(identifier("rich-editor")).isFalse();
        assertThat(identifier("1st")).isFalse();
        for (JsonNode c : catalogs()) {
            String id = c.path("catalogId").asText();
            for (String name : Catalogs.componentNames(c)) {
                assertThat(identifier(name)).as(id + " component " + name).isTrue();
                Iterator<String> props = c.path("components").path(name).path("properties").fieldNames();
                while (props.hasNext()) {
                    String p = props.next();
                    assertThat(ENVELOPE.contains(p) || identifier(p)).as(id + "/" + name + " property " + p).isTrue();
                }
                JsonNode comp = c.path("components").path(name).path("properties");
                assertThat(comp.has("@catalogId") && comp.has("@accessibility")).as(id + "/" + name + " declares @catalogId and @accessibility").isTrue();
            }
            c.path("functions").fieldNames().forEachRemaining(f -> assertThat(identifier(f)).as(id + " function " + f).isTrue());
        }
    }

    @Test
    void aClientFunctionIsCalledWithFunctionCallsShape() {
        for (String name : VizCatalog.FUNCTIONS) {
            JsonNode f = VizCatalog.catalog().path("functions").path(name);
            assertThat(f.path("properties").has("@call")).as(name).isTrue();
            assertThat(f.path("properties").path("args").path("type").asText()).as(name + "'s args are an object").isEqualTo("object");
        }
        // an agent's function is called with the same 1.0 functionCall shape, and never under a client function's name
        @SuppressWarnings("unchecked")
        Map<String, Object> call = (Map<String, Object>) Surfaces.functionCall("lookUp", Map.of("claim", Map.of("@path", "/claimId"))).get("functionCall");
        assertThat(call).containsEntry("@call", "lookUp").containsKey("args");
        for (String name : VizCatalog.FUNCTIONS) {
            assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> Surfaces.functionCall(name, Map.of()))).as(name).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void theDocumentsUseJsonSchema2020Keywords() {
        for (JsonNode c : catalogs()) {
            List<String> found = new ArrayList<>();
            walk(c, "", found);
            assertThat(found).as(c.path("catalogId").asText() + " uses keywords 2020-12 replaced").isEmpty();
        }
    }

    /** Collects the places a pre-2020-12 keyword appears in a schema position. */
    static void walk(JsonNode node, String at, List<String> found) {
        if (node.isObject()) {
            if (node.has("definitions")) {
                found.add(at + "/definitions");
            }
            if (node.has("dependencies")) {
                found.add(at + "/dependencies");
            }
            if (node.has("additionalItems")) {
                found.add(at + "/additionalItems");
            }
            if (node.path("items").isArray()) {
                found.add(at + "/items (array form)");
            }
            for (String bound : List.of("exclusiveMinimum", "exclusiveMaximum")) {
                if (node.path(bound).isBoolean()) {
                    found.add(at + "/" + bound + " (boolean form)");
                }
            }
            Iterator<Map.Entry<String, JsonNode>> it = node.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> e = it.next();
                // an enum's or a const's values, and an example, are data, not schema
                if (!List.of("enum", "const", "examples", "default").contains(e.getKey())) {
                    walk(e.getValue(), at + "/" + e.getKey(), found);
                }
            }
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                walk(node.get(i), at + "/" + i, found);
            }
        }
    }

    @Test
    void theVisualisationCatalogDocumentIsPinned() throws IOException {
        String json = new ObjectMapper().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).writerWithDefaultPrettyPrinter()
                .writeValueAsString(new ObjectMapper().treeToValue(VizCatalog.catalog(), Map.class)) + "\n";
        Path golden = Path.of("src/test/resources/golden/viz_catalog.json");
        if (!Files.exists(golden)) {
            Files.createDirectories(golden.getParent());
            Files.writeString(golden, json, StandardCharsets.UTF_8);
        }
        assertThat(json).as("the open visualisation catalog is pinned; delete the file to regenerate").isEqualTo(Files.readString(golden, StandardCharsets.UTF_8));
    }
}
