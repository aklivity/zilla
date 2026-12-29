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
package io.aklivity.zilla.runtime.binding.a2a.kafka.credentials;

/**
 * Transforms the credentials carried in the correlation credentials header of a record between the form
 * the binding uses and the form it produces to and consumes from the topic.
 * <p>
 * Instances are single-threaded, owned by the worker that attached the binding. Both operations
 * complete synchronously. Without an installed implementation the binding carries the credentials as they are.
 * </p>
 */
public interface A2aKafkaCredentialsProtection
{
    /**
     * Transforms credentials before they are produced.
     * <p>
     * Returns {@code null} when the credentials cannot be transformed, for example because the material they
     * depend on is no longer available. The binding then produces the record without the credentials header
     * and never produces the credentials as they are.
     * </p>
     *
     * @param credentials  the credentials as the binding uses them
     * @return the bytes to produce, or {@code null} if the credentials cannot be transformed
     */
    byte[] protect(
        byte[] credentials);

    /**
     * Reverses {@link #protect(byte[])} for credentials consumed from a record.
     * <p>
     * Returns {@code null} when the consumed bytes cannot be reversed, for example because they were
     * not produced by this implementation or no longer verify. The binding then treats the record as carrying
     * missing or invalid credentials, and never uses the consumed bytes in their place.
     * </p>
     *
     * @param protectedCredentials  the bytes as consumed from the record
     * @return the credentials as the binding uses them, or {@code null} if they cannot be reversed
     */
    byte[] unprotect(
        byte[] protectedCredentials);
}
