/*
 * Copyright 2021-2026 Aklivity Inc
 *
 * Licensed under the Aklivity Community License (the "License"); you may not use
 * this file except in compliance with the License.  You may obtain a copy of the
 * License at
 *
 *   https://www.aklivity.io/aklivity-community-license/
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OF ANY KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations under the License.
 */
package io.aklivity.zilla.runtime.binding.a2a.push;

/**
 * Protects the values one binding persists in its store, for the options the binding is attached with.
 * Handlers are invoked on the engine worker that owns the binding handler, one value at a time. Both
 * methods complete synchronously.
 */
public interface A2aPushProtectionHandler
{
    /**
     * Protects a value before it is persisted. The value returned is what the store holds; the format is
     * protection-specific.
     *
     * @param value  the value as the binding uses it
     * @return the value to persist
     */
    String protect(
        String value);

    /**
     * Reverses {@link #protect(String)} for a value read back from the store.
     * <p>
     * Returns {@code null} when the persisted value cannot be revealed, for example because it was not
     * protected by this handler or no longer authenticates. The binding then treats the value as absent and
     * never uses the persisted form in its place.
     * </p>
     *
     * @param protectedValue  the value as read from the store
     * @return the value as the binding uses it, or {@code null} if it cannot be revealed
     */
    String reveal(
        String protectedValue);
}
