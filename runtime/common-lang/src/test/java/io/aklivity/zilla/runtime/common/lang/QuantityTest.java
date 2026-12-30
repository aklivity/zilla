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
package io.aklivity.zilla.runtime.common.lang;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

public class QuantityTest
{
    @Test
    public void shouldParsePlainNumber()
    {
        assertEquals(100L, Quantity.parse("100").value());
        assertEquals(0L, Quantity.parse("0").value());
    }

    @Test
    public void shouldParseSizeSuffixes()
    {
        assertEquals(1L, Quantity.parse("1B").value());
        assertEquals(1_000L, Quantity.parse("1kB").value());
        assertEquals(1_000_000L, Quantity.parse("1MB").value());
        assertEquals(2_000_000_000L, Quantity.parse("2GB").value());
        assertEquals(1_000_000_000_000L, Quantity.parse("1TB").value());
        assertEquals(1_024L, Quantity.parse("1KiB").value());
        assertEquals(65_536L, Quantity.parse("64KiB").value());
        assertEquals(1_048_576L, Quantity.parse("1MiB").value());
        assertEquals(1_073_741_824L, Quantity.parse("1GiB").value());
        assertEquals(1_099_511_627_776L, Quantity.parse("1TiB").value());
    }

    @Test
    public void shouldRejectOtherText()
    {
        for (String text : new String[] { "", "-1", "1.5MB", "1 MB", "1mb", "1KB", "1MB/s", "1Mbit", "MB" })
        {
            assertThrows(IllegalArgumentException.class, () -> Quantity.parse(text));
        }
    }

    @Test
    public void shouldRejectTooLarge()
    {
        assertThrows(IllegalArgumentException.class, () -> Quantity.parse("9223372036854775807kB"));
        assertThrows(IllegalArgumentException.class, () -> Quantity.parse("99999999999999999999"));
    }

    @Test
    public void shouldCompareByValue()
    {
        assertEquals(Quantity.parse("1kB"), Quantity.parse("1000"));
        assertEquals(Quantity.parse("1kB").hashCode(), Quantity.parse("1000").hashCode());
        assertNotEquals(Quantity.parse("1kB"), Quantity.parse("1KiB"));
        assertEquals("1000", Quantity.parse("1kB").toString());
    }
}
