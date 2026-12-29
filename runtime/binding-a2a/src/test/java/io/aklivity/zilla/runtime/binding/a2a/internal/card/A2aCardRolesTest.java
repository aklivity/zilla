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

import java.io.StringReader;
import java.util.List;

import jakarta.json.Json;
import jakarta.json.JsonObject;

import org.junit.Test;

public class A2aCardRolesTest
{
    @Test
    public void shouldInjectRolesIntoCardSkills()
    {
        final JsonObject card = Json.createReader(new StringReader("{\"skills\":[{\"id\":\"weather\"},{\"id\":\"forecast\"}," +
            "{\"id\":\"secured\",\"securityRequirements\":[{\"schemes\":{\"basic\":{\"list\":[]}}}]}," +
            "\"ignored\"]}")).readObject();

        assertThat(A2aCardRoles.inject(card, skill -> "weather".equals(skill) ? List.of() : List.of("agents:" + skill))
            .toString(),
            equalTo("{\"skills\":[{\"id\":\"weather\"},{\"id\":\"forecast\",\"securityRequirements\":" +
            "[{\"schemes\":{\"oauth2\":{\"list\":[\"agents:forecast\"]}}}]},{\"id\":\"secured\",\"securityRequirements\":" +
            "[{\"schemes\":{\"basic\":{\"list\":[]}}},{\"schemes\":{\"oauth2\":{\"list\":[\"agents:secured\"]}}}]}," +
            "\"ignored\"]}"));
    }
}
