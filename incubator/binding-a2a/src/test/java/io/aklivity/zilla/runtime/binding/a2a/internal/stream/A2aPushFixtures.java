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
package io.aklivity.zilla.runtime.binding.a2a.internal.stream;

import java.net.InetAddress;
import java.net.UnknownHostException;

public final class A2aPushFixtures
{
    private A2aPushFixtures()
    {
    }

    public static InetAddress[] resolveHost(
        String host) throws UnknownHostException
    {
        return switch (host)
        {
        case "client.example.com" -> address(host, 93, 184, 216, 34);
        case "internal.example.com" -> address(host, 10, 0, 0, 5);
        default -> literal(host);
        };
    }

    private static InetAddress[] literal(
        String host) throws UnknownHostException
    {
        if (!host.matches("[0-9.]+|\\[?[0-9a-f:]+\\]?"))
        {
            throw new UnknownHostException(host);
        }

        return new InetAddress[] {InetAddress.getByName(host)};
    }

    private static InetAddress[] address(
        String host,
        int... octets) throws UnknownHostException
    {
        final byte[] bytes = new byte[octets.length];

        for (int i = 0; i < octets.length; i++)
        {
            bytes[i] = (byte) octets[i];
        }

        return new InetAddress[] {InetAddress.getByAddress(host, bytes)};
    }
}
