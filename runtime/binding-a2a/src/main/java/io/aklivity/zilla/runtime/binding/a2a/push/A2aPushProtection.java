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
 * Transforms the sensitive values of a push registration, the receiver credentials and the notification
 * token, between the form the binding uses and the form it persists in the configured store.
 * <p>
 * Instances are single-threaded, owned by the worker that attached the binding. Both operations
 * complete synchronously. Without an installed implementation the binding persists the values as they are.
 * </p>
 */
public interface A2aPushProtection
{
    /**
     * Transforms a value before it is persisted.
     * <p>
     * Returns {@code null} when the value cannot be transformed, for example because the material it
     * depends on is no longer available. The binding then persists nothing for the registration that
     * carries the value and answers the request with an internal error.
     * </p>
     *
     * @param value  the value as the binding uses it
     * @return the bytes to persist, or {@code null} if the value cannot be transformed
     */
    byte[] protect(
        byte[] value);

    /**
     * Reverses {@link #protect(byte[])} for a value read back from the store.
     * <p>
     * Returns {@code null} when the persisted bytes cannot be reversed, for example because they were
     * not produced by this implementation or no longer verify. The binding then never uses the
     * persisted form in its place.
     * </p>
     *
     * @param persisted  the bytes as read from the store
     * @return the value as the binding uses it, or {@code null} if it cannot be reversed
     */
    byte[] unprotect(
        byte[] persisted);
}
