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

import java.util.List;
import java.util.Map;

/**
 * The open {@code agentspaces-work} catalog: the components people work with in a business application (Stepper for a
 * guided intake, Board for cards in lanes, Calendar for dated work by day or by resource, RichEditor for notes and
 * tables, FlowCanvas for typed nodes and edges), as one JSON document in
 * A2UI's catalog shape beside {@link VizCatalog}. A renderer ships it as its own bundle entry, and a page mixes its
 * components with agentspaces-viz through each component's {@code @catalogId}. Every move a component offers has a
 * keyboard and menu way as well as drag, an editor stores sanitized CommonMark, never HTML, and a canvas stores plain
 * {@code {nodes, edges}} data ({@code $defs/FlowGraph}).
 */
public final class WorkCatalog {

    public static final String ID = "agentspaces-work";
    public static final String CATALOG_PATH = "/catalogs/agentspaces-work/catalog.json";
    public static final List<String> COMPONENTS = List.of("Stepper", "Board", "Calendar", "RichEditor", "FlowCanvas");
    /** The WAI-ARIA Authoring Practices pattern each component follows. */
    public static final Map<String, String> PATTERNS = Map.of("Stepper", "tabs", "Board", "listbox", "Calendar", "grid", "RichEditor", "toolbar", "FlowCanvas", "toolbar");

    private WorkCatalog() {
    }

    /** The catalog document. */
    public static JsonNode catalog() {
        return Catalogs.read(CATALOG_PATH);
    }

    /** The component names the catalog declares, in the catalog's order. */
    public static List<String> componentNames() {
        return Catalogs.componentNames(catalog());
    }
}
