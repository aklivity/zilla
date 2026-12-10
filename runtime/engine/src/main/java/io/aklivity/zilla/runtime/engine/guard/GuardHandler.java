/*
 * Copyright 2021-2026 Aklivity Inc.
 *
 * Aklivity licenses this file to you under the Apache License,
 * version 2.0 (the "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at:
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */
package io.aklivity.zilla.runtime.engine.guard;

import java.util.List;

import jakarta.json.JsonValue;

/**
 * Manages authorization sessions for streams passing through a guarded binding.
 * <p>
 * A {@code GuardHandler} is obtained from {@link GuardContext#attach(GuardConfig)} and is
 * confined to a single I/O thread. It maintains the set of currently active sessions and
 * evaluates credential validity on the hot path without blocking or synchronization.
 * </p>
 * <p>
 * Sessions are identified by an opaque {@code long} session id returned by
 * {@link #reauthorize}. A session id of {@link #NOT_AUTHORIZED} indicates failure.
 * </p>
 *
 * @see GuardContext
 */
public interface GuardHandler
{
    /** Sentinel session id indicating that authorization failed or is not valid. */
    long NOT_AUTHORIZED = 0L;

    /**
     * Sentinel session id indicating the credentials are recognized but require an
     * out-of-band pre-authorization step before a session can be created. The caller
     * should then invoke {@link #preauthorize} to obtain the URL the user must visit.
     * <p>
     * The value is encoded with the high bit set and {@link #MASK_AUTHORIZED} bits zero,
     * so callers can use {@code (sessionId & MASK_AUTHORIZED) != 0} to test for a valid
     * session and {@code (sessionId & MASK_AUTHORIZED) == 0} to test for any
     * unauthorized result without enumerating the individual sentinel values.
     * </p>
     */
    long NEEDS_PREAUTHORIZE = 0x8000_0000_0000_0000L;

    /**
     * Bitmask isolating the bits that hold a valid session id. Used by callers to test
     * a return value from {@link #reauthorize}: {@code (sessionId & MASK_AUTHORIZED) != 0}
     * if the session id is valid (i.e. neither {@link #NOT_AUTHORIZED} nor
     * {@link #NEEDS_PREAUTHORIZE}).
     */
    long MASK_AUTHORIZED = 0x7fff_ffff_ffff_ffffL;

    /** Sentinel expiry time indicating a session that never expires. */
    long EXPIRES_NEVER = Long.MAX_VALUE;

    /**
     * Validates the given credentials and returns a session id for the authorized session.
     * <p>
     * <b>Decides locally and returns on the caller's stack.</b> This variant never performs
     * I/O and never blocks; it answers only from what the guard already holds. A guard that
     * cannot reach a decision without I/O returns {@link #NOT_AUTHORIZED} here, and the
     * caller uses {@link #reauthorize(long, long, long, String, LongCompletionCallback)}
     * instead when it is prepared to wait for a decision.
     * </p>
     * <p>
     * Possible outcomes:
     * <ul>
     *   <li>positive session id — credentials accepted, session created</li>
     *   <li>{@link #NOT_AUTHORIZED} — credentials rejected, or no local decision available</li>
     *   <li>{@link #NEEDS_PREAUTHORIZE} — credentials recognized but the upstream has no
     *       prior consent for this subject; the caller should invoke {@link #preauthorize}
     *       to obtain a URL for the user to visit</li>
     * </ul>
     * </p>
     * <p>
     * <b>A positive session id obliges the caller to release it.</b> The caller must invoke
     * {@link #deauthorize} exactly once with that session id, when the stream or connection
     * that acquired it ends — whether it closes cleanly, is aborted, or is reset. Neither
     * {@link #NOT_AUTHORIZED} nor {@link #NEEDS_PREAUTHORIZE} creates a session, so neither
     * requires a matching {@link #deauthorize} call.
     * </p>
     *
     * @param traceId    the trace identifier for diagnostics
     * @param bindingId  the binding identifier requesting authorization
     * @param contextId  a context identifier (e.g., connection id), or {@code 0} if none
     * @param credentials  the raw credential string; the format is guard-specific
     * @return a positive session id if authorized, {@link #NOT_AUTHORIZED} on failure,
     *         or {@link #NEEDS_PREAUTHORIZE} if pre-authorization is required first
     */
    long reauthorize(
        long traceId,
        long bindingId,
        long contextId,
        String credentials);

    /**
     * Async variant of {@link #reauthorize} for callers prepared to wait for an
     * authorization decision, including one that requires non-blocking I/O (for example,
     * an upstream token exchange after an out-of-band consent step).
     * <p>
     * <b>Completes asynchronously, always.</b> {@code completion} fires <em>strictly
     * later</em> than this call returns — never on the caller's stack, even when the guard
     * could decide locally and inline. A guard that decides locally still defers delivery
     * by one tick, typically via {@code EngineContext.dispatch}. The callback fires on the
     * engine worker thread that invoked this method; an implementation doing off-thread
     * work is responsible for hopping back onto that thread first. So the caller observes
     * "callback runs on my thread, later" in every case, and never has to handle a
     * reentrant completion.
     * </p>
     * <p>
     * Whether authorization is resolved synchronously or asynchronously is therefore the
     * caller's choice, expressed by which overload it invokes — not something an individual
     * guard varies. Exceptions raised while deciding are routed to
     * {@link CompletionCallback#failed}, also strictly later than this call returns.
     * </p>
     * <p>
     * The {@code contextId} supplied at the call site is echoed back through the
     * callback so a single shared {@link LongCompletionCallback} instance can route
     * results to the correct stream — typically by issuing a {@code Signaler}
     * signal — without per-call lambda capture.
     * </p>
     * <p>
     * The same release obligation as the synchronous overload applies to a positive
     * session id delivered to {@code completion}: the caller must invoke
     * {@link #deauthorize} exactly once with that session id, when the stream or
     * connection that acquired it ends.
     * </p>
     *
     * @param traceId      the trace identifier for diagnostics
     * @param bindingId    the binding identifier requesting authorization
     * @param contextId    a context identifier (e.g., connection id), or {@code 0} if none
     * @param credentials  the raw credential string; the format is guard-specific
     * @param completion   callback invoked with a positive session id on success,
     *                     {@link #NOT_AUTHORIZED} on failure, or {@link #NEEDS_PREAUTHORIZE}
     *                     if pre-authorization is required first
     */
    void reauthorize(
        long traceId,
        long bindingId,
        long contextId,
        String credentials,
        LongCompletionCallback completion);

    /**
     * Invalidates and releases the given session.
     * <p>
     * Every positive session id returned by {@link #reauthorize} must be released with
     * exactly one matching call to this method, once the stream or connection that
     * acquired it ends — whether it closes cleanly, is aborted, or is reset. A guard is
     * entitled to retain per-session state (e.g. identity, attributes, credentials,
     * expiry) for as long as a session remains unreleased, so an acquiring caller that
     * never releases causes that state to accumulate for the life of the process.
     * </p>
     *
     * @param sessionId  the session identifier to deauthorize
     */
    void deauthorize(
        long sessionId);

    /**
     * Returns the identity string associated with an authorized session
     * (e.g., the JWT {@code sub} claim).
     *
     * @param sessionId  the session identifier
     * @return the identity string, or {@code null} if the session is not recognized
     */
    String identity(
        long sessionId);

    /**
     * Returns the value of a named attribute for an authorized session,
     * preserving the structure of the value.
     * <p>
     * A {@code null} result means the attribute is absent, while {@link JsonValue#NULL}
     * means the attribute is present with an explicit JSON null value. Callers that need a
     * text form render the value as text, with a string value rendered without surrounding quotes.
     * </p>
     *
     * @param sessionId  the session identifier
     * @param name       the attribute name
     * @return the attribute value, or {@code null} if not present
     */
    JsonValue attribute(
        long sessionId,
        String name);

    /**
     * Returns the raw credential string for an authorized session
     * (e.g., the original JWT bearer token).
     *
     * @param sessionId  the session identifier
     * @return the credential string
     */
    String credentials(
        long sessionId);

    /**
     * Returns whether the given session holds all of the specified roles.
     * <p>
     * Used by bindings that need to test dynamic, per-item role requirements at
     * serving time. The role names are guard-specific.
     * </p>
     *
     * @param sessionId  the session identifier
     * @param roles      the required roles
     * @return {@code true} if the session holds every role in the list
     */
    boolean verify(
        long sessionId,
        List<String> roles);

    /**
     * Returns the UTC millisecond timestamp at which this session expires and must be
     * re-authorized. Returns {@link #EXPIRES_NEVER} for sessions with no expiry.
     *
     * @param sessionId  the session identifier
     * @return the expiration time in UTC milliseconds
     */
    long expiresAt(
        long sessionId);

    /**
     * Returns the UTC millisecond timestamp at which this session should next be challenged.
     * <p>
     * This may be earlier than {@link #expiresAt} when a challenge window is configured,
     * allowing proactive re-authorization before the session actually expires.
     * Falls back to {@link #expiresAt} if no challenge window is configured.
     * </p>
     *
     * @param sessionId  the session identifier
     * @return the challenge time in UTC milliseconds
     */
    long expiringAt(
        long sessionId);

    /**
     * Returns {@code true} if the session should be challenged at the given time, and records
     * that the challenge was issued.
     * <p>
     * The guard handler may assume a challenge was sent if this method returns {@code true},
     * and will not return {@code true} again for the same session until conditions change.
     * </p>
     *
     * @param sessionId  the session identifier
     * @param now        the current time in UTC milliseconds
     * @return {@code true} if a challenge should be sent now, {@code false} otherwise
     */
    boolean challenge(
        long sessionId,
        long now);

    /**
     * Begins the out-of-band pre-authorization step for the in-flight request and returns
     * the URL the user must visit to complete it. Returns {@code null} for guards that
     * never require pre-authorization; the default implementation returns {@code null}.
     * <p>
     * A caller may invoke this after {@link #reauthorize} returns
     * {@link #NEEDS_PREAUTHORIZE} to recover an authorization URL to surface upstream.
     * Once the user completes the step and {@code callback} is invoked, the caller
     * passes the resulting URL back to {@link #reauthorize} as the credentials.
     * </p>
     *
     * @param traceId    the trace identifier for diagnostics
     * @param bindingId  the binding identifier requesting authorization
     * @param contextId  a context identifier (e.g., connection id), or {@code 0} if none
     * @param sessionId  a session id already established for the request by another guard,
     *                   or {@code 0} if none; the format and use are guard-specific
     * @param callback   the URL the upstream should redirect the user back to once the
     *                   pre-authorization step is complete; the guard treats this as
     *                   opaque and embeds it on the returned URL in whatever form the
     *                   upstream protocol requires
     * @return the URL the user must visit, or {@code null} if not applicable
     */
    default String preauthorize(
        long traceId,
        long bindingId,
        long contextId,
        long sessionId,
        String callback)
    {
        return null;
    }

    /**
     * Async variant of {@link #preauthorize(long, long, long, long, String)} for callers
     * prepared to wait for the pre-authorization URL, including one that is not yet
     * available when the call is made.
     * <p>
     * A {@code null} result delivered to {@code completion} means pre-authorization is not
     * applicable, exactly as a {@code null} return does from the synchronous overload. A
     * guard whose result is still pending completes later, when it is ready, rather than
     * answering {@code null} in the meantime.
     * </p>
     * <p>
     * <b>Completes asynchronously, always.</b> {@code completion} fires <em>strictly
     * later</em> than this call returns — never on the caller's stack, even when the guard
     * could decide locally and inline. A guard that decides locally still defers delivery
     * by one tick, typically via {@code EngineContext.dispatch}. The callback fires on the
     * engine worker thread that invoked this method; an implementation doing off-thread
     * work is responsible for hopping back onto that thread first. Exceptions raised while
     * deciding are routed to {@link CompletionCallback#failed}, also strictly later than
     * this call returns.
     * </p>
     * <p>
     * The {@code contextId} supplied at the call site is echoed back through the
     * callback so a single shared {@link CompletionCallback} instance can route
     * results to the correct stream without per-call lambda capture.
     * </p>
     *
     * @param traceId    the trace identifier for diagnostics
     * @param bindingId  the binding identifier requesting authorization
     * @param contextId  a context identifier (e.g., connection id), or {@code 0} if none
     * @param sessionId  a session id already established for the request by another guard,
     *                   or {@code 0} if none; the format and use are guard-specific
     * @param callback   the URL the upstream should redirect the user back to once the
     *                   pre-authorization step is complete; the guard treats this as
     *                   opaque and embeds it on the returned URL in whatever form the
     *                   upstream protocol requires
     * @param completion callback invoked with the URL the user must visit, or {@code null}
     *                   if not applicable
     */
    void preauthorize(
        long traceId,
        long bindingId,
        long contextId,
        long sessionId,
        String callback,
        CompletionCallback<String> completion);

    /**
     * Generic completion handler for asynchronous guard operations, modelled after
     * {@link java.nio.channels.CompletionHandler}. The {@code contextId} supplied by
     * the caller is echoed back to both methods so a single shared callback instance
     * can dispatch results to the originating stream — typically via {@code Signaler}
     * — without per-call lambda capture.
     *
     * @param <V> the result type
     */
    interface CompletionCallback<V>
    {
        /**
         * Invoked when the operation completes successfully.
         *
         * @param contextId  the {@code contextId} supplied to the originating call
         * @param result     the operation result
         */
        void completed(
            long contextId,
            V result);

        /**
         * Invoked when the operation fails.
         *
         * @param contextId  the {@code contextId} supplied to the originating call
         * @param ex         the failure cause
         */
        void failed(
            long contextId,
            Throwable ex);
    }

    /**
     * Specialisation of {@link CompletionCallback} for {@code long}-valued results,
     * avoiding boxing on the hot path. Implementations override only the primitive
     * {@link #completed(long, long)} method; the boxed bridge is provided by default.
     */
    interface LongCompletionCallback extends CompletionCallback<Long>
    {
        @Override
        default void completed(
            long contextId,
            Long result)
        {
            completed(contextId, result.longValue());
        }

        /**
         * Primitive {@code long} variant of {@link #completed(long, Long)}.
         *
         * @param contextId  the {@code contextId} supplied to the originating call
         * @param result     the operation result
         */
        void completed(
            long contextId,
            long result);
    }
}
