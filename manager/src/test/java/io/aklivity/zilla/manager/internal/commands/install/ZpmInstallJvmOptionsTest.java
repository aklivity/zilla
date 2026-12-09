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
package io.aklivity.zilla.manager.internal.commands.install;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.github.rvesse.airline.Cli;

import io.aklivity.zilla.manager.internal.ZpmCli;

public class ZpmInstallJvmOptionsTest
{
    private static final String PROBE = """
        package test.%1$s;
        public class Probe
        {
            public static void main(String[] args) throws Exception
            {
                java.lang.reflect.Field value = String.class.getDeclaredField("value");
                value.setAccessible(true);
                System.out.println("opened");
            }
        }
        """;

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private Path repositoryDir;

    @Before
    public void setUp() throws Exception
    {
        repositoryDir = folder.newFolder("repository").toPath();
        new ZpmTestRepository(repositoryDir)
            .pom("opens", "")
            .pom("plain", "")
            .pom("unsupported", "")
            .moduleJar("opens", "test.opens", "test.opens.Probe", PROBE.formatted("opens"),
                Map.of(ZpmJvmOptions.DESCRIPTOR, "--add-opens=java.base/java.lang=${module}\n"))
            .moduleJar("plain", "test.plain", "test.plain.Probe", PROBE.formatted("plain"), Map.of())
            .moduleJar("unsupported", "test.unsupported", "test.unsupported.Probe", PROBE.formatted("unsupported"),
                Map.of(ZpmJvmOptions.DESCRIPTOR, "-Dfoo=bar\n"));
    }

    @Test
    public void shouldBakeDeclaredOptionsIntoTheImage() throws Exception
    {
        Path outputDir = install("opens");

        Process probe = run(outputDir, "-m", "test.opens/test.opens.Probe");

        assertThat(output(probe), containsString("opened"));
        assertThat(probe.waitFor(), equalTo(0));
    }

    @Test
    public void shouldNotOpenPackagesWhenNoOptionIsDeclared() throws Exception
    {
        Path outputDir = install("plain");

        Process probe = run(outputDir, "-m", "test.plain/test.plain.Probe");

        assertThat(errors(probe), containsString("InaccessibleObjectException"));
        assertThat(probe.waitFor(), not(equalTo(0)));
    }

    @Test
    public void shouldStartModuleWithoutUnknownModuleWarnings() throws Exception
    {
        Path outputDir = install("opens");

        Process probe = run(outputDir, "-m", "test.opens/test.opens.Probe");

        assertThat(errors(probe), not(containsString("Unknown module")));
        assertThat(probe.waitFor(), equalTo(0));
    }

    @Test
    public void shouldGenerateLauncherWithOnlyDynamicOptions() throws Exception
    {
        Path outputDir = install("opens");

        String launcher = Files.readString(outputDir.resolve("zilla"), UTF_8);

        assertThat(launcher, containsString("-Dzilla.directory="));
        assertThat(launcher, containsString("--sun-misc-unsafe-memory-access=deny"));
        assertThat(launcher, not(containsString("--add-opens")));
        assertThat(launcher, not(containsString("--enable-native-access")));
    }

    @Test
    public void shouldFailInstallNamingTheModuleWhenOptionIsNotSupported() throws Exception
    {
        RuntimeException ex = assertThrows(RuntimeException.class, () -> install("unsupported"));

        assertThat(ex.getCause().getMessage(), containsString("test.unsupported"));
        assertThat(ex.getCause().getMessage(), containsString("-Dfoo=bar"));
    }

    private Path install(
        String artifactId) throws IOException
    {
        Path configDir = folder.newFolder(String.format("config-%s", artifactId)).toPath();
        Files.writeString(configDir.resolve("zpm.json"), String.format("""
            {
              "repositories": [ "%s" ],
              "dependencies": [ "test:%s:1.0" ]
            }
            """, repositoryDir.toUri(), artifactId), UTF_8);

        Path outputDir = folder.getRoot().toPath().resolve(String.format("zpm-%s", artifactId));

        String[] args =
        {
            "install",
            "--config-directory", configDir.toString(),
            "--lock-directory", outputDir.resolve("lock").toString(),
            "--output-directory", outputDir.toString(),
            "--launcher-directory", outputDir.toString(),
            "--exclude-local-repository",
            "--silent"
        };

        Runnable install = new Cli<Runnable>(ZpmCli.class).parse(args);
        install.run();

        return outputDir;
    }

    private static Process run(
        Path outputDir,
        String... args) throws IOException
    {
        String[] command = new String[args.length + 1];
        command[0] = outputDir.resolve("image/bin/java").toString();
        System.arraycopy(args, 0, command, 1, args.length);

        return new ProcessBuilder(command).start();
    }

    private static String output(
        Process process) throws IOException
    {
        return new String(process.getInputStream().readAllBytes(), UTF_8);
    }

    private static String errors(
        Process process) throws IOException
    {
        return new String(process.getErrorStream().readAllBytes(), UTF_8);
    }
}
