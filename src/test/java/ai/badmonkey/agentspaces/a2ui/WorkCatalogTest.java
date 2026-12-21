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
 * The open work catalog {@code agentspaces-work}: its own catalog id in this jar, an A2UI 1.0 document of five
 * components (Stepper, Board, Calendar, RichEditor, FlowCanvas), each closed and naming the actions it runs as A2UI
 * actions, the fields of a step sharing agentspaces-viz's field spec, and the document pinned. Release 2 (srad/a2ui-remix.md
 * RMX-K-06, K-11, K-12): FlowCanvas, the calendar's resource view and the editor's tables, each golden surface checked
 * against its component's schema.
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
        assertThat(catalog.at("/components/FlowCanvas/properties/changeAction/$ref").asText()).endsWith("common_types.json#/$defs/Action");
        assertThat(catalog.at("/components/Calendar/properties/view/enum").toString()).isEqualTo("[\"month\",\"week\",\"day\",\"agenda\",\"resource\"]");
        // a step's fields are agentspaces-viz's field spec: the same eighteen input types as Form
        assertThat(catalog.at("/$defs/FieldSpec")).isEqualTo(VizCatalog.catalog().at("/$defs/FieldSpec"));
        assertThat(catalog.at("/$defs/FieldSpec/properties/type/enum")).hasSize(18);
        assertThat(catalog.at("/components/RichEditor/description").asText()).contains("never HTML").contains("pipe table");
        List<String> any = new java.util.ArrayList<>();
        catalog.at("/$defs/anyComponent/oneOf").forEach(r -> any.add(r.path("$ref").asText()));
        assertThat(any).containsExactlyElementsOf(WorkCatalog.COMPONENTS.stream().map(n -> "#/components/" + n).toList());
    }

    /** RMX-K-06: FlowCanvas reads and writes {nodes, edges} at value, its palette typed, its ports directed, nothing that runs. */
    @Test
    void flowCanvasIsClosedTypedAndStoresPlainData() {
        JsonNode catalog = WorkCatalog.catalog();
        JsonNode flow = catalog.at("/components/FlowCanvas");
        assertThat(flow.path("additionalProperties").asBoolean(true)).isFalse();
        assertThat(flow.path("required").toString()).isEqualTo("[\"component\",\"value\",\"palette\"]");
        assertThat(flow.at("/properties/value/pattern").asText()).isEqualTo("^/");
        assertThat(flow.at("/properties/palette/items/$ref").asText()).isEqualTo("#/$defs/FlowNodeType");
        assertThat(flow.at("/properties/grid/default").asInt()).isEqualTo(16);
        assertThat(catalog.at("/$defs/FlowPort/properties/direction/enum").toString()).isEqualTo("[\"in\",\"out\"]");
        assertThat(catalog.at("/$defs/FlowNodeType/properties/ports/items/$ref").asText()).isEqualTo("#/$defs/FlowPort");
        assertThat(catalog.at("/$defs/FlowField/properties/type/enum").toString()).isEqualTo("[\"text\",\"number\",\"select\",\"checkbox\"]");
        assertThat(catalog.at("/$defs/FlowGraph/required").toString()).isEqualTo("[\"nodes\",\"edges\"]");
        // a node's data holds plain values only: no object, so no markup or code rides in a sketch
        assertThat(catalog.at("/$defs/FlowGraph/properties/nodes/items/properties/data/additionalProperties/type").toString()).isEqualTo("[\"string\",\"number\",\"boolean\"]");
        assertThat(flow.path("description").asText()).contains("drag is never the only way");
        assertThat(WorkCatalog.PATTERNS).containsEntry("FlowCanvas", "toolbar");
    }

    /** Every golden surface of the work catalog validates against its component's schema, and a wrong one is refused. */
    @Test
    void theWorkGoldensValidateAgainstTheCatalogSchema() throws IOException {
        JsonNode catalog = WorkCatalog.catalog();
        JsonNode goldens = new ObjectMapper().readTree(Path.of("src/test/resources/golden/surfaces.json").toFile()).path("surfaces");
        List<String> seen = new java.util.ArrayList<>();
        for (JsonNode g : goldens) {
            if (!WorkCatalog.ID.equals(g.path("catalogId").asText())) {
                continue;
            }
            for (JsonNode envelope : g.path("envelopes")) {
                for (JsonNode c : envelope.at("/updateComponents/components")) {
                    String name = c.path("component").asText();
                    if (!WorkCatalog.COMPONENTS.contains(name)) {
                        continue;
                    }
                    assertThat(SchemaCheck.problems(catalog, catalog.at("/components/" + name), c, "")).as(g.path("surfaceId").asText()).isEmpty();
                    seen.add(name + (g.has("state") ? "/" + g.path("state").asText() : ""));
                }
            }
            // a canvas's stored flow is a FlowGraph
            JsonNode flow = g.at("/envelopes/2/updateDataModel/value/flow");
            if (!flow.isMissingNode()) {
                assertThat(SchemaCheck.problems(catalog, catalog.at("/$defs/FlowGraph"), flow, "")).isEmpty();
                seen.add("FlowGraph");
            }
        }
        assertThat(seen).contains("FlowCanvas", "FlowGraph", "Calendar/resource", "RichEditor/table").containsAll(WorkCatalog.COMPONENTS);
        ObjectMapper json = new ObjectMapper();
        JsonNode flowCanvas = catalog.at("/components/FlowCanvas");
        String ok = "{\"id\":\"f\",\"component\":\"FlowCanvas\",\"value\":\"/flow\",\"palette\":[{\"type\":\"room\",\"ports\":[]}]}";
        assertThat(SchemaCheck.problems(catalog, flowCanvas, json.readTree(ok), "")).isEmpty();
        assertThat(SchemaCheck.problems(catalog, flowCanvas, json.readTree(ok.replace("\"/flow\"", "\"flow\"")), "")).anyMatch(p -> p.contains("/value"));
        assertThat(SchemaCheck.problems(catalog, flowCanvas, json.readTree(ok.replace("}]}", "}],\"onClick\":\"x\"}")), "")).anyMatch(p -> p.contains("onClick"));
        assertThat(SchemaCheck.problems(catalog, flowCanvas, json.readTree(ok.replace("\"ports\":[]", "\"ports\":[{\"id\":\"p\",\"direction\":\"sideways\"}]")), ""))
                .anyMatch(p -> p.contains("/palette/0/ports/0/direction"));
        assertThat(SchemaCheck.problems(catalog, flowCanvas, json.readTree(ok.replace(",\"palette\":[{\"type\":\"room\",\"ports\":[]}]", "")), "")).anyMatch(p -> p.contains("palette"));
        JsonNode calendar = catalog.at("/components/Calendar");
        String cal = "{\"id\":\"c\",\"component\":\"Calendar\",\"rows\":\"/r\",\"startField\":\"s\",\"titleField\":\"t\",\"resourceField\":\"crew\",\"view\":\"resource\"}";
        assertThat(SchemaCheck.problems(catalog, calendar, json.readTree(cal), "")).isEmpty();
        assertThat(SchemaCheck.problems(catalog, calendar, json.readTree(cal.replace("\"resource\"}", "\"year\"}")), "")).anyMatch(p -> p.contains("/view"));
        JsonNode graph = catalog.at("/$defs/FlowGraph");
        assertThat(SchemaCheck.problems(catalog, graph, json.readTree("{\"nodes\":[{\"id\":\"n\",\"type\":\"t\",\"x\":0,\"y\":0,\"data\":{\"html\":{\"a\":1}}}],\"edges\":[]}"), ""))
                .anyMatch(p -> p.contains("/nodes/0/data/html"));
    }

    /**
     * The part of JSON Schema 2020-12 the work catalog's components use, enough to check a component against its schema:
     * type, const, enum, pattern, minLength, minimum, maximum, minItems, maxItems, required, properties,
     * additionalProperties, items, oneOf and a local $ref. A reference to A2UI's common types (an action, the
     * accessibility attributes) takes any value of the right kind here; the renderer and the platform's validator check
     * those.
     */
    static final class SchemaCheck {

        static List<String> problems(JsonNode root, JsonNode schema, JsonNode v, String at) {
            List<String> out = new java.util.ArrayList<>();
            check(root, schema, v, at, out);
            return out;
        }

        private static void check(JsonNode root, JsonNode s, JsonNode v, String at, List<String> out) {
            if (s.has("$ref")) {
                String ref = s.path("$ref").asText();
                if (ref.startsWith("#/")) {
                    check(root, root.at(ref.substring(1)), v, at, out);
                }
                return;
            }
            if (s.has("const") && !s.path("const").equals(v)) {
                out.add(at + " is not " + s.path("const"));
            }
            if (s.has("enum")) {
                boolean in = false;
                for (JsonNode e : s.path("enum")) {
                    in |= e.equals(v);
                }
                if (!in) {
                    out.add(at + " is not one of " + s.path("enum"));
                }
            }
            if (s.has("type")) {
                List<String> types = new java.util.ArrayList<>();
                if (s.path("type").isArray()) {
                    s.path("type").forEach(t -> types.add(t.asText()));
                } else {
                    types.add(s.path("type").asText());
                }
                if (types.stream().noneMatch(t -> is(t, v))) {
                    out.add(at + " is not " + types);
                    return;
                }
            }
            if (s.has("oneOf")) {
                int matched = 0;
                for (JsonNode o : s.path("oneOf")) {
                    matched += problems(root, o, v, at).isEmpty() ? 1 : 0;
                }
                if (matched != 1) {
                    out.add(at + " matches " + matched + " of oneOf");
                }
            }
            if (v.isTextual()) {
                if (s.has("pattern") && !java.util.regex.Pattern.compile(s.path("pattern").asText()).matcher(v.asText()).find()) {
                    out.add(at + " does not match " + s.path("pattern").asText());
                }
                if (s.has("minLength") && v.asText().length() < s.path("minLength").asInt()) {
                    out.add(at + " is shorter than " + s.path("minLength").asInt());
                }
            }
            if (v.isNumber()) {
                if (s.has("minimum") && v.asDouble() < s.path("minimum").asDouble()) {
                    out.add(at + " is under " + s.path("minimum"));
                }
                if (s.has("maximum") && v.asDouble() > s.path("maximum").asDouble()) {
                    out.add(at + " is over " + s.path("maximum"));
                }
            }
            if (v.isArray()) {
                if (s.has("minItems") && v.size() < s.path("minItems").asInt()) {
                    out.add(at + " has fewer than " + s.path("minItems").asInt() + " items");
                }
                if (s.has("maxItems") && v.size() > s.path("maxItems").asInt()) {
                    out.add(at + " has more than " + s.path("maxItems").asInt() + " items");
                }
                if (s.has("items")) {
                    for (int i = 0; i < v.size(); i++) {
                        check(root, s.path("items"), v.get(i), at + "/" + i, out);
                    }
                }
            }
            if (v.isObject()) {
                for (JsonNode r : s.path("required")) {
                    if (!v.has(r.asText())) {
                        out.add(at + "/" + r.asText() + " is required");
                    }
                }
                v.fields().forEachRemaining(f -> {
                    JsonNode p = s.path("properties").path(f.getKey());
                    if (!p.isMissingNode()) {
                        check(root, p, f.getValue(), at + "/" + f.getKey(), out);
                    } else if (s.path("additionalProperties").isBoolean() && !s.path("additionalProperties").asBoolean()) {
                        out.add(at + "/" + f.getKey() + " is not a property of the component");
                    } else if (s.path("additionalProperties").isObject()) {
                        check(root, s.path("additionalProperties"), f.getValue(), at + "/" + f.getKey(), out);
                    }
                });
            }
        }

        private static boolean is(String type, JsonNode v) {
            return switch (type) {
                case "string" -> v.isTextual();
                case "integer" -> v.isIntegralNumber();
                case "number" -> v.isNumber();
                case "boolean" -> v.isBoolean();
                case "object" -> v.isObject();
                case "array" -> v.isArray();
                case "null" -> v.isNull();
                default -> true;
            };
        }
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
