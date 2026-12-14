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

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A bounded set of keys that is safe to share between threads: it keeps at most {@code capacity} keys and forgets the
 * oldest one first. A pen uses it to hand out each action once without growing for ever.
 */
final class SeenKeys {

    private final int capacity;
    private final LinkedHashMap<String, Boolean> keys;

    SeenKeys(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("a seen-keys set holds at least one key, not " + capacity);
        }
        this.capacity = capacity;
        this.keys = new LinkedHashMap<>(16, 0.75f, false) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                return size() > SeenKeys.this.capacity;
            }
        };
    }

    /** Adds the key; true when the set did not hold it. */
    synchronized boolean add(String key) {
        return keys.putIfAbsent(key, Boolean.TRUE) == null;
    }

    synchronized int size() {
        return keys.size();
    }

    int capacity() {
        return capacity;
    }
}
