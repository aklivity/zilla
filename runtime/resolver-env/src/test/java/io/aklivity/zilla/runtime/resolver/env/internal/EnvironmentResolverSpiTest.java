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
package io.aklivity.zilla.runtime.resolver.env.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.aklivity.zilla.runtime.engine.Configuration;

public class EnvironmentResolverSpiTest
{
    @TempDir
    Path directory;

    @Test
    public void shouldResolveFromProcessEnvironment()
    {
        EnvironmentResolverSpi resolver = new EnvironmentResolverSpi(Map.of("TOKEN", "from-process"), null);

        assertEquals("from-process", resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldNotResolveUnsetVariable()
    {
        EnvironmentResolverSpi resolver = new EnvironmentResolverSpi(Map.of(), null);

        assertNull(resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldResolveEmptyVariable()
    {
        EnvironmentResolverSpi resolver = new EnvironmentResolverSpi(Map.of("TOKEN", ""), null);

        assertEquals("", resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldResolveFromFile() throws IOException
    {
        EnvironmentResolverSpi resolver = new EnvironmentResolverSpi(Map.of(), write("TOKEN=from-file\n"));

        assertEquals("from-file", resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldPreferProcessEnvironmentOverFile() throws IOException
    {
        EnvironmentResolverSpi resolver =
            new EnvironmentResolverSpi(Map.of("TOKEN", "from-process"), write("TOKEN=from-file\n"));

        assertEquals("from-process", resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldPreferEmptyProcessEnvironmentOverFile() throws IOException
    {
        EnvironmentResolverSpi resolver = new EnvironmentResolverSpi(Map.of("TOKEN", ""), write("TOKEN=from-file\n"));

        assertEquals("", resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldResolveFileVariableMissingFromProcessEnvironment() throws IOException
    {
        EnvironmentResolverSpi resolver =
            new EnvironmentResolverSpi(Map.of("OTHER", "from-process"), write("TOKEN=from-file\n"));

        assertEquals("from-file", resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldIgnoreCommentsAndBlankLines() throws IOException
    {
        EnvironmentResolverSpi resolver =
            new EnvironmentResolverSpi(Map.of(), write("# comment\n\n   \n  # indented comment\nTOKEN=from-file\n"));

        assertEquals("from-file", resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldIgnoreExportPrefix() throws IOException
    {
        EnvironmentResolverSpi resolver = new EnvironmentResolverSpi(Map.of(), write("export TOKEN=from-file\n"));

        assertEquals("from-file", resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldTrimUnquotedValue() throws IOException
    {
        EnvironmentResolverSpi resolver = new EnvironmentResolverSpi(Map.of(), write("TOKEN =  from-file  \n"));

        assertEquals("from-file", resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldStripInlineComment() throws IOException
    {
        EnvironmentResolverSpi resolver = new EnvironmentResolverSpi(Map.of(), write("TOKEN=from-file # comment\n"));

        assertEquals("from-file", resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldKeepHashWithinUnquotedValue() throws IOException
    {
        EnvironmentResolverSpi resolver = new EnvironmentResolverSpi(Map.of(), write("TOKEN=from#file\n"));

        assertEquals("from#file", resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldKeepEqualsWithinValue() throws IOException
    {
        EnvironmentResolverSpi resolver = new EnvironmentResolverSpi(Map.of(), write("TOKEN=abc==\n"));

        assertEquals("abc==", resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldResolveSingleQuotedValueLiterally() throws IOException
    {
        EnvironmentResolverSpi resolver = new EnvironmentResolverSpi(Map.of(), write("TOKEN='from #file\\n'\n"));

        assertEquals("from #file\\n", resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldResolveDoubleQuotedValueWithEscapes() throws IOException
    {
        EnvironmentResolverSpi resolver =
            new EnvironmentResolverSpi(Map.of(), write("TOKEN=\"from #file\\n\\t\\r\\\"\\\\\"\n"));

        assertEquals("from #file\n\t\r\"\\", resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldResolveEmptyQuotedValue() throws IOException
    {
        EnvironmentResolverSpi resolver = new EnvironmentResolverSpi(Map.of(), write("TOKEN=\"\"\n"));

        assertEquals("", resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldResolveLastDuplicate() throws IOException
    {
        EnvironmentResolverSpi resolver = new EnvironmentResolverSpi(Map.of(), write("TOKEN=first\nTOKEN=last\n"));

        assertEquals("last", resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldIgnoreLineWithoutAssignment() throws IOException
    {
        EnvironmentResolverSpi resolver = new EnvironmentResolverSpi(Map.of(), write("NOT_AN_ASSIGNMENT\nTOKEN=from-file\n"));

        assertEquals("from-file", resolver.resolve("TOKEN"));
        assertNull(resolver.resolve("NOT_AN_ASSIGNMENT"));
    }

    @Test
    public void shouldNotResolveFromMissingFile()
    {
        EnvironmentResolverSpi resolver = new EnvironmentResolverSpi(Map.of(), directory.resolve("missing.env"));

        assertNull(resolver.resolve("TOKEN"));
    }

    @Test
    public void shouldCreateResolverWithoutFile()
    {
        EnvironmentResolverFactorySpi factory = new EnvironmentResolverFactorySpi();

        assertEquals("env", factory.type());
        assertNull(factory.create(new Configuration(new Properties())).resolve("ZILLA_RESOLVER_ENV_TEST_UNSET"));
    }

    @Test
    public void shouldCreateResolverWithFile() throws IOException
    {
        Path file = write("ZILLA_RESOLVER_ENV_TEST_FILE=from-file\n");
        Properties properties = new Properties();
        properties.setProperty("zilla.resolver.env.file", file.toString());

        EnvironmentResolverFactorySpi factory = new EnvironmentResolverFactorySpi();

        assertEquals("from-file", factory.create(new Configuration(properties)).resolve("ZILLA_RESOLVER_ENV_TEST_FILE"));
    }

    private Path write(
        String content) throws IOException
    {
        return Files.writeString(directory.resolve(".env"), content);
    }
}
