/*
 * Copyright 2026 Bad Monkey, Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package ai.badmonkey.agentspaces.a2ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The repository's text is public (rule B, 2026-12-22): no file cites a platform-only design document, and none names
 * the platform. The list of platform-only documents and the rule's wording live once, in
 * {@code src/test/resources/public-text/platform-documents.txt}. Every text file git lists (tracked, or new and not
 * ignored) is read: sources and their comments, docs, the README, the CHANGELOG and the resources that ship in the jar,
 * such as the catalogs' {@code examples.json}. Build output, binary files, the list and this test are not. Outside a git
 * checkout there is nothing to check, and the test passes.
 */
class PublicTextTest {

    private static final String LIST = "src/test/resources/public-text/platform-documents.txt";
    private static final String SELF = "src/test/java/ai/badmonkey/agentspaces/a2ui/PublicTextTest.java";
    private static final Set<String> SKIPPED_DIRS = Set.of("target", ".git", "node_modules", "build", "dist");

    /** A platform name: the {@code bma} prefix and its parts, the platform's namespaces, projects and product name. */
    private static final Pattern NAMES = Pattern.compile("(?<![A-Za-z0-9])[Bb][Mm][Aa](?:[-_][A-Za-z0-9]+)*(?![A-Za-z0-9])"
            + "|badmonkey\\.ai/(?:ns|console|platform|package|ucp)(?![A-Za-z0-9])|enterprise-(?:platform|runtime)"
            + "|(?i:bad monkey agentic ai platform)|(?<![A-Za-z])Evolution(?![A-Za-z])");

    record Finding(String file, int line, String text) {
        @Override
        public String toString() {
            return file + ":" + line + ": " + text;
        }
    }

    @Test
    void theScannerFindsEachKindOfPlatformReference(@TempDir Path root) throws IOException {
        write(root.resolve("src/main/java/A.java"), "// the default check (srad/a2ui-remix.md §6.8)\nclass A {}\n");
        write(root.resolve("README.md"), "See [person subjects](docs/person-subject.md).\n");
        write(root.resolve("src/main/resources/catalogs/x/examples.json"), "{ \"description\": \"as the bma-console does\" }\n");
        write(root.resolve("src/test/java/BTest.java"), "// labels (kismet-life-patterns §10.13)\n");
        write(root.resolve("src/test/java/CTest.java"), "// the caught-up signal (srad/replica-caught-up.md §2.5)\n");
        List<String> files = List.of("src/main/java/A.java", "README.md", "src/main/resources/catalogs/x/examples.json",
                "src/test/java/BTest.java", "src/test/java/CTest.java");

        assertThat(scan(root, files, Files.readString(Path.of(LIST)), Set.of()))
                .extracting(Finding::file, Finding::line, Finding::text)
                .containsExactly(
                        tuple("src/main/java/A.java", 1, "srad/a2ui-remix"),
                        tuple("README.md", 1, "person-subject.md"),
                        tuple("src/main/resources/catalogs/x/examples.json", 1, "bma-console"),
                        tuple("src/test/java/BTest.java", 1, "kismet-life-patterns §"));
    }

    @Test
    void thePublicTextCitesNoPlatformDocumentAndNamesNoPlatform() throws IOException, InterruptedException {
        List<String> files = listed(Path.of("."));
        if (files == null) {
            return;
        }
        List<Finding> found = scan(Path.of("."), files, Files.readString(Path.of(LIST)), Set.of(LIST, SELF));
        assertThat(found)
                .as("rule B (%s): say what and why, or cite a SPEC section:%n%s", LIST,
                        found.stream().map(Finding::toString).collect(Collectors.joining("\n")))
                .isEmpty();
    }

    /** A reference: {@code srad/} and a name, a name and {@code .md}, {@code .html} or {@code §}, or {@code a2ui-remix}. */
    static Pattern documentPattern(String listText) {
        String alternatives = Arrays.stream(listText.split("\n"))
                .map(String::strip)
                .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                .sorted(Comparator.comparingInt(String::length).reversed())
                .map(Pattern::quote)
                .collect(Collectors.joining("|"));
        return Pattern.compile("(?<![A-Za-z0-9_-])(?:srad/(?:bma-[A-Za-z0-9-]+|" + alternatives + ")(?![A-Za-z0-9_-])"
                + "|(?:bma-[A-Za-z0-9-]+|" + alternatives + ")(?:\\.md|\\.html|\\s?§)|a2ui-remix)");
    }

    /** Every platform-only document reference and platform name in the public text under a root. */
    static List<Finding> scan(Path root, List<String> files, String listText, Set<String> skipped) throws IOException {
        Pattern documents = documentPattern(listText);
        List<Finding> found = new ArrayList<>();
        for (String name : files) {
            String[] parts = name.split("/");
            if (skipped.contains(name) || Arrays.stream(parts, 0, parts.length - 1).anyMatch(SKIPPED_DIRS::contains)) {
                continue;
            }
            Path path = root.resolve(name);
            if (!Files.isRegularFile(path) || Files.size(path) > 5_000_000) {
                continue;
            }
            byte[] bytes = Files.readAllBytes(path);
            if (isBinary(bytes)) {
                continue;
            }
            String[] lines = new String(bytes, StandardCharsets.UTF_8).split("\n", -1);
            for (int index = 0; index < lines.length; index++) {
                for (Pattern pattern : List.of(documents, NAMES)) {
                    Matcher matcher = pattern.matcher(lines[index]);
                    while (matcher.find()) {
                        found.add(new Finding(name, index + 1, matcher.group()));
                    }
                }
            }
        }
        return found;
    }

    /** The files git lists under a root, tracked or new and not ignored; null outside a git checkout. */
    private static List<String> listed(Path root) throws IOException, InterruptedException {
        Process git;
        try {
            git = new ProcessBuilder("git", "ls-files", "-co", "--exclude-standard", "-z")
                    .directory(root.toFile()).redirectErrorStream(false).start();
        } catch (IOException noGit) {
            return null;
        }
        byte[] out = git.getInputStream().readAllBytes();
        if (git.waitFor() != 0) {
            return null;
        }
        return Arrays.stream(new String(out, StandardCharsets.UTF_8).split("\0")).filter(s -> !s.isEmpty()).toList();
    }

    private static boolean isBinary(byte[] bytes) {
        for (int at = 0; at < Math.min(bytes.length, 8192); at++) {
            if (bytes[at] == 0) {
                return true;
            }
        }
        return false;
    }

    private static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }
}
