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
package io.aklivity.zilla.runtime.binding.mqtt.internal.stream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MqttOwnershipRecordTest
{
    private static final String SEPARATOR = MqttOwnershipRecord.FIELD_SEPARATOR;
    private static final String NONCE = "1-100";

    @Test
    public void shouldNotDecodeAbsentOrEmptyValue()
    {
        assertNull(MqttOwnershipRecord.decode(null));
        assertNull(MqttOwnershipRecord.decode(""));
    }

    @Test
    public void shouldDecodeStrongRecord()
    {
        final MqttOwnershipRecord record = MqttOwnershipRecord.decode("host" + SEPARATOR + NONCE + SEPARATOR + "token");

        assertTrue(record.strong);
        assertEquals("host", record.identity);
        assertEquals("token", record.token);
    }

    @Test
    public void shouldDecodeWeakRecord()
    {
        final MqttOwnershipRecord record = MqttOwnershipRecord.decode("W/1" + SEPARATOR + NONCE + SEPARATOR + "token");

        assertFalse(record.strong);
        assertEquals("1", record.identity);
        assertEquals("token", record.token);
    }

    @Test
    public void shouldDecodeRecordWithoutToken()
    {
        final MqttOwnershipRecord record = MqttOwnershipRecord.decode("host" + SEPARATOR + NONCE);

        assertEquals("host", record.identity);
        assertNull(record.token);
    }

    @Test
    public void shouldMatchNonceOfStrongRecord()
    {
        assertTrue(MqttOwnershipRecord.hasNonce("host" + SEPARATOR + NONCE + SEPARATOR + "token", NONCE));
    }

    @Test
    public void shouldMatchNonceOfWeakRecord()
    {
        assertTrue(MqttOwnershipRecord.hasNonce("W/1" + SEPARATOR + NONCE + SEPARATOR + "token", NONCE));
    }

    @Test
    public void shouldMatchNonceOfRecordWithoutToken()
    {
        assertTrue(MqttOwnershipRecord.hasNonce("host" + SEPARATOR + NONCE, NONCE));
        assertTrue(MqttOwnershipRecord.hasNonce("host" + SEPARATOR + NONCE + SEPARATOR, NONCE));
    }

    @Test
    public void shouldNotMatchDifferentNonce()
    {
        assertFalse(MqttOwnershipRecord.hasNonce("host" + SEPARATOR + "2-100" + SEPARATOR + "token", NONCE));
    }

    @Test
    public void shouldNotMatchNonceThatExtendsExpectedNonce()
    {
        assertFalse(MqttOwnershipRecord.hasNonce("host" + SEPARATOR + NONCE + "0" + SEPARATOR + "token", NONCE));
    }

    @Test
    public void shouldNotMatchRecordWithoutNonce()
    {
        assertFalse(MqttOwnershipRecord.hasNonce("host", NONCE));
        assertFalse(MqttOwnershipRecord.hasNonce("W/host", NONCE));
        assertFalse(MqttOwnershipRecord.hasNonce("host" + SEPARATOR + SEPARATOR + "token", NONCE));
    }
}
