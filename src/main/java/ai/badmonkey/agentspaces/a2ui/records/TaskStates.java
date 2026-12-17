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

import java.util.List;

/**
 * The task states of the A2A specification, the words {@link WorkingOn} and {@link ChatProgress} carry in {@code state}.
 * {@link #ALL} is A2A 1.0's eight writable states; {@code TASK_STATE_UNSPECIFIED} is a reader's fallback and never
 * written. {@link #V1} is the six that {@link WorkingOn} and version 1 of {@link ChatProgress} take.
 */
public final class TaskStates {

    public static final String SUBMITTED = "submitted";
    public static final String WORKING = "working";
    public static final String INPUT_REQUIRED = "input-required";
    public static final String COMPLETED = "completed";
    public static final String FAILED = "failed";
    public static final String CANCELED = "canceled";
    /** The agent decided not to do the task: a rule declined it before any work (A2A 1.0, terminal). */
    public static final String REJECTED = "rejected";
    /** The task waits for the person's sign-in or consent (A2A 1.0, interrupted). */
    public static final String AUTH_REQUIRED = "auth-required";
    /** The six of A2A 0.2, in its order: what {@link WorkingOn} and version 1 of {@link ChatProgress} take. */
    public static final List<String> V1 = List.of(SUBMITTED, WORKING, INPUT_REQUIRED, COMPLETED, FAILED, CANCELED);
    /** The eight writable states of A2A 1.0: the six of {@link #V1}, then the two A2A 1.0 added. */
    public static final List<String> ALL = List.of(SUBMITTED, WORKING, INPUT_REQUIRED, COMPLETED, FAILED, CANCELED, REJECTED, AUTH_REQUIRED);

    private TaskStates() {
    }

    /** Whether the task ended (A2A 1.0's terminal states): completed, failed, canceled or rejected. */
    public static boolean isFinal(String state) {
        return COMPLETED.equals(state) || FAILED.equals(state) || CANCELED.equals(state) || REJECTED.equals(state);
    }

    /** Whether the task waits for someone (A2A 1.0's interrupted states): input-required or auth-required. */
    public static boolean isInterrupted(String state) {
        return INPUT_REQUIRED.equals(state) || AUTH_REQUIRED.equals(state);
    }

    static String require(String state) {
        if (!ALL.contains(state)) {
            throw new IllegalArgumentException("state must be one of the A2A task states " + ALL + ": " + state);
        }
        return state;
    }

    static String requireV1(String state) {
        if (!V1.contains(state)) {
            throw new IllegalArgumentException("state must be one of the A2A task states " + V1 + ": " + state);
        }
        return state;
    }
}
