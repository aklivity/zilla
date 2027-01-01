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
package io.aklivity.zilla.runtime.binding.a2a.internal.card;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.sameInstance;

import java.io.StringReader;
import java.util.Set;

import jakarta.json.Json;
import jakarta.json.JsonObject;

import org.junit.Test;

public class A2aCardCapabilitiesTest
{
    private static final String CARD = "{\"name\":\"weather\",\"capabilities\":{\"streaming\":true," +
        "\"pushNotifications\":true,\"extendedAgentCard\":true},\"skills\":[{\"id\":\"forecast\"}]}";

    @Test
    public void shouldRetractCapabilitiesOfOperationsNotPermitted()
    {
        final JsonObject card = Json.createReader(new StringReader(CARD)).readObject();

        assertThat(A2aCardCapabilities.derive(card, Set.of("SendMessage", "GetAgentCard")::contains).toString(),
            equalTo("{\"name\":\"weather\",\"capabilities\":{\"streaming\":false," +
            "\"pushNotifications\":false,\"extendedAgentCard\":false},\"skills\":[{\"id\":\"forecast\"}]}"));
    }

    @Test
    public void shouldRetainStreamingWhenEitherStreamingOperationPermitted()
    {
        final JsonObject card = Json.createReader(new StringReader(CARD)).readObject();

        assertThat(A2aCardCapabilities.derive(card, Set.of("SubscribeToTask")::contains).toString(),
            equalTo("{\"name\":\"weather\",\"capabilities\":{\"streaming\":true," +
            "\"pushNotifications\":false,\"extendedAgentCard\":false},\"skills\":[{\"id\":\"forecast\"}]}"));
    }

    @Test
    public void shouldRetainCapabilitiesOfOperationsPermitted()
    {
        final JsonObject card = Json.createReader(new StringReader(CARD)).readObject();

        assertThat(A2aCardCapabilities.derive(card, operation -> true), sameInstance(card));
    }

    @Test
    public void shouldNotAdvertiseCapabilitiesTheCardDoesNotDeclare()
    {
        final JsonObject card = Json.createReader(new StringReader("{\"name\":\"weather\",\"capabilities\":{}}")).readObject();

        assertThat(A2aCardCapabilities.derive(card, operation -> true), sameInstance(card));
    }

    @Test
    public void shouldDeriveCardWithoutCapabilities()
    {
        final JsonObject card = Json.createReader(new StringReader("{\"name\":\"weather\"}")).readObject();

        assertThat(A2aCardCapabilities.derive(card, operation -> false), sameInstance(card));
    }
}
