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
package ai.badmonkey.agentspaces.a2ui.records;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ChatProgress in A2A 1.0 and AG-UI words (SPEC §6.1a.7): one fixture per row of the two
 * mapping tables, and the derived lapse.
 */
class ChatProgressMappingTest {

    static final Instant AT = Instant.parse("2026-12-16T10:00:00Z");

    static ChatProgress line(String state, List<ChatProgress.Step> steps, String message, String code) {
        return new ChatProgress(ChatProgress.V2, "progress-m-1", "main", "m-1", "workbench", state, steps, AT, message, code);
    }

    static final ChatProgress.Step READ = new ChatProgress.Step("read q3.csv", ChatProgress.Step.READ, "data/q3.csv", AT);
    static final ChatProgress.Step TOOL = new ChatProgress.Step("called crm.search", ChatProgress.Step.TOOL, "crm", AT.plusSeconds(1));

    @Test
    void eachStateMapsToItsA2aTaskStatus() {
        for (String s : TaskStates.ALL) {
            assertThat(ChatProgressMapping.toA2aStatus(line(s, List.of(), "", "")).get("state"))
                    .isEqualTo("TASK_STATE_" + s.toUpperCase(java.util.Locale.ROOT).replace('-', '_'));
        }
        Map<String, Object> rejected = ChatProgressMapping.toA2aStatus(line(TaskStates.REJECTED, List.of(), "The assistant has used its allowance for now. Try again later.", "budget"));
        assertThat(rejected.get("state")).isEqualTo("TASK_STATE_REJECTED");
        assertThat(rejected.get("timestamp")).as("at is the timestamp").isEqualTo("2026-12-16T10:00:00Z");
        assertThat(rejected.get("message")).isEqualTo(Map.of("role", "ROLE_AGENT",
                "parts", List.of(Map.of("text", "The assistant has used its allowance for now. Try again later.")), "metadata", Map.of("agentspaces.code", "budget")));
        Map<String, Object> auth = ChatProgressMapping.toA2aStatus(line(TaskStates.AUTH_REQUIRED, List.of(), "The assistant is waiting for your sign-in.", "sign-in"));
        assertThat(auth.get("state")).isEqualTo("TASK_STATE_AUTH_REQUIRED");
        // no message when both are empty, no metadata when the code is
        assertThat(ChatProgressMapping.toA2aStatus(line(TaskStates.COMPLETED, List.of(), "", ""))).doesNotContainKey("message");
        @SuppressWarnings("unchecked")
        Map<String, Object> words = (Map<String, Object>) ChatProgressMapping.toA2aStatus(line(TaskStates.FAILED, List.of(), "No luck.", "")).get("message");
        assertThat(words).doesNotContainKey("metadata");
        // a v1 line (null message and code) maps as an empty pair
        ChatProgress v1 = new ChatProgress(ChatProgress.V1, "progress-m-1", "main", "m-1", "workbench", TaskStates.FAILED, List.of(), AT);
        assertThat(ChatProgressMapping.toA2aStatus(v1)).containsOnlyKeys("state", "timestamp");
    }

    @Test
    void aLapsedWorkingLineIsFailedWithAgentStopped() {
        Map<String, Object> lapsed = ChatProgressMapping.lapsedA2aStatus(AT);
        assertThat(lapsed.get("state")).isEqualTo("TASK_STATE_FAILED");
        assertThat(lapsed.get("message")).isEqualTo(Map.of("role", "ROLE_AGENT", "parts", List.of(Map.of("text", "The agent stopped.")),
                "metadata", Map.of("agentspaces.code", "agent-stopped")));
        assertThat(ChatProgressMapping.lapsedAgUi()).isEqualTo(Map.of("type", "RUN_ERROR", "message", "The agent stopped.", "code", "agent-stopped"));
    }

    @Test
    void theFirstSightIsRunStartedAndEachNewStepIsAStep() {
        ChatProgress submitted = line(TaskStates.SUBMITTED, List.of(), null, null);
        assertThat(ChatProgressMapping.toAgUi(null, submitted)).containsExactly(Map.of("type", "RUN_STARTED", "threadId", "main", "runId", "progress-m-1"));
        ChatProgress reading = line(TaskStates.WORKING, List.of(READ), null, null);
        assertThat(ChatProgressMapping.toAgUi(submitted, reading)).extracting(e -> e.get("type")).containsExactly("STEP_STARTED", "STEP_FINISHED");
        assertThat(ChatProgressMapping.toAgUi(submitted, reading).get(0).get("stepName")).isEqualTo("read q3.csv");
        ChatProgress calling = line(TaskStates.WORKING, List.of(READ, TOOL), null, null);
        List<Map<String, Object>> events = ChatProgressMapping.toAgUi(reading, calling);
        assertThat(events).extracting(e -> e.get("type")).as("a tool step is also a tool call")
                .containsExactly("STEP_STARTED", "TOOL_CALL_START", "TOOL_CALL_END", "STEP_FINISHED");
        assertThat(events.get(1).get("toolCallName")).isEqualTo("crm");
        assertThat(events.get(1).get("toolCallId")).isEqualTo(events.get(2).get("toolCallId"));
        assertThat(ChatProgressMapping.toAgUi(calling, calling)).as("nothing new, nothing emitted").isEmpty();
    }

    @Test
    void completedFinishesInterruptedPausesAndTheRestAreRunErrors() {
        ChatProgress working = line(TaskStates.WORKING, List.of(), null, null);
        assertThat(ChatProgressMapping.toAgUi(working, line(TaskStates.COMPLETED, List.of(), "", "")))
                .containsExactly(Map.of("type", "RUN_FINISHED", "threadId", "main", "runId", "progress-m-1", "outcome", "success"));
        for (String s : List.of(TaskStates.INPUT_REQUIRED, TaskStates.AUTH_REQUIRED)) {
            assertThat(ChatProgressMapping.toAgUi(working, line(s, List.of(), "Waiting for you.", "confirm")))
                    .as(s).containsExactly(Map.of("type", "RUN_FINISHED", "threadId", "main", "runId", "progress-m-1", "outcome", "interrupt",
                            "interrupt", Map.of("message", "Waiting for you.", "code", "confirm")));
        }
        assertThat(ChatProgressMapping.toAgUi(working, line(TaskStates.FAILED, List.of(), "The assistant could not reach its model right now.", "timeout")))
                .containsExactly(Map.of("type", "RUN_ERROR", "message", "The assistant could not reach its model right now.", "code", "timeout"));
        assertThat(ChatProgressMapping.toAgUi(working, line(TaskStates.REJECTED, List.of(), "Refused.", "guardrail")))
                .containsExactly(Map.of("type", "RUN_ERROR", "message", "Refused.", "code", "guardrail"));
        assertThat(ChatProgressMapping.toAgUi(working, line(TaskStates.CANCELED, List.of(), "", "person-stopped")))
                .as("no message: the stock words").containsExactly(Map.of("type", "RUN_ERROR", "message", "The answer was stopped.", "code", "person-stopped"));
        assertThat(ChatProgressMapping.toAgUi(working, line(TaskStates.REJECTED, List.of(), "", "")))
                .containsExactly(Map.of("type", "RUN_ERROR", "message", "The agent declined the request."));
        // first seen already ended: started, then its end
        assertThat(ChatProgressMapping.toAgUi(null, line(TaskStates.FAILED, List.of(), "x", "timeout"))).extracting(e -> e.get("type"))
                .containsExactly("RUN_STARTED", "RUN_ERROR");
    }
}
