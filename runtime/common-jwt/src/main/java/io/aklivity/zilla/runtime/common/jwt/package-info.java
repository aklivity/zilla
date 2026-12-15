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
/**
 * JSON Web Key (RFC 7517), JSON Web Key Set (RFC 7517 section 5) and JSON Web Signature (RFC 7515) support.
 *
 * <p>Supported key types ({@link io.aklivity.zilla.runtime.common.jwt.Jwk}):</p>
 * <ul>
 *   <li>{@code RSA} (modulus of at least 2048 bits), {@code EC} (P-256, P-384, P-521) and {@code OKP} (Ed25519, Ed448)
 *       public keys</li>
 *   <li>{@code oct} symmetric keys (RFC 7518 section 6.4), exposed as a {@link javax.crypto.SecretKey}</li>
 * </ul>
 *
 * <p>Supported JWS algorithms ({@link io.aklivity.zilla.runtime.common.jwt.JwsAlgorithm}):</p>
 * <ul>
 *   <li>{@code RS256}, {@code RS384}, {@code RS512}, {@code PS256}, {@code PS384}, {@code PS512}</li>
 *   <li>{@code ES256}, {@code ES384}, {@code ES512}</li>
 *   <li>{@code EdDSA}</li>
 *   <li>{@code HS256}, {@code HS384}, {@code HS512}, which accept only an {@code oct} key at least as long as the
 *       hash output (RFC 7518 section 3.2); every other algorithm refuses an {@code oct} key</li>
 * </ul>
 *
 * <p>Unsupported: {@code none}, key wrapping, {@code key_ops} and encrypted JWTs.</p>
 *
 * <p>A {@link io.aklivity.zilla.runtime.common.jwt.Jwks} fails as a whole when any of its keys is invalid or has an
 * unsupported key type, or when two keys share a {@code kid}, so a malformed set is never silently reduced.</p>
 */
package io.aklivity.zilla.runtime.common.jwt;
