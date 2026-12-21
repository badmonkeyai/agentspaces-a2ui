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

/**
 * The open {@code agentspaces-blocks} catalog: the blocks an agent writes inside an answer, drawn by reviewed components
 * (CodeBlock, Diagram, DependencyGraph, ChartBlock, TableBlock). Each component names the fence languages it draws
 * ({@code fences}); a Chat whose {@code blocks} names one draws such a block of its Markdown answers with it, and each
 * component also draws on its own from its {@code source}. None runs code an agent wrote.
 */
public final class BlocksCatalog {

    public static final String ID = "agentspaces-blocks";
    public static final String CATALOG_PATH = "/catalogs/agentspaces-blocks/catalog.json";
    public static final List<String> COMPONENTS = List.of("CodeBlock", "Diagram", "DependencyGraph", "ChartBlock", "TableBlock");
    /**
     * The fence languages a Chat's {@code blocks} may name: each component's, image for a Markdown image of the app's files,
     * and a2ui for an agent's A2UI Express block, which the host compiles, checks and draws as a small screen under the answer.
     */
    public static final List<String> FENCES = List.of("code", "mermaid", "deps", "graph", "chart", "csv", "table", "image", "a2ui");

    private BlocksCatalog() {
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
