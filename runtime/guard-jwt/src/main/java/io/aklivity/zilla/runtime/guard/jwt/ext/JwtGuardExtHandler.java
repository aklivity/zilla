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
package io.aklivity.zilla.runtime.guard.jwt.ext;

/**
 * Handles the credentials presented to one jwt guard, for the options the guard is attached
 * with. Handlers are invoked on the engine worker that owns the guard handler, one credential at a time.
 */
public interface JwtGuardExtHandler
{
    /**
     * Transforms the credentials as presented into the credentials the guard verifies. The credentials
     * returned are those verified and, when authorization succeeds, those retained for the authorized
     * session. This method completes synchronously.
     * <p>
     * Returning {@code null} fails authorization, exactly as when the guard itself rejects the credentials.
     * The default returns {@code credentials} unchanged.
     * </p>
     *
     * @param credentials  the credentials as presented
     * @return the credentials to verify, or {@code null} if the credentials cannot be accepted
     */
    default String transform(
        String credentials)
    {
        return credentials;
    }
}
