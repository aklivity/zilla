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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.Assert.assertThrows;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.module.ModuleDescriptor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import io.aklivity.zilla.manager.internal.commands.install.cache.ZpmArtifact;
import io.aklivity.zilla.manager.internal.commands.install.cache.ZpmArtifactId;
import io.aklivity.zilla.manager.internal.commands.install.cache.ZpmModule;

public class ZpmJvmOptionsTest
{
    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void shouldExpandModuleToken()
    {
        List<String> options = ZpmJvmOptions.merge(Map.of(
            "test.a", List.of("--add-opens=java.base/java.lang=${module}")));

        assertThat(options, contains("--add-opens=java.base/java.lang=test.a"));
    }

    @Test
    public void shouldSortByModuleNameThenDeclarationOrder()
    {
        Map<String, List<String>> declarations = new HashMap<>();
        declarations.put("test.b", List.of("--add-opens=java.base/java.io=${module}"));
        declarations.put("test.a", List.of(
            "--add-opens=java.base/java.nio=${module}",
            "--add-exports=java.base/jdk.internal.misc=${module}"));

        assertThat(ZpmJvmOptions.merge(declarations), contains(
            "--add-opens=java.base/java.nio=test.a",
            "--add-exports=java.base/jdk.internal.misc=test.a",
            "--add-opens=java.base/java.io=test.b"));
    }

    @Test
    public void shouldDropDuplicateOptions()
    {
        Map<String, List<String>> declarations = new HashMap<>();
        declarations.put("test.a", List.of("--add-opens=java.base/java.lang=ALL-UNNAMED"));
        declarations.put("test.b", List.of("--add-opens=java.base/java.lang=ALL-UNNAMED"));

        assertThat(ZpmJvmOptions.merge(declarations), contains("--add-opens=java.base/java.lang=ALL-UNNAMED"));
    }

    @Test
    public void shouldMergeEnableNativeAccessIntoOneCommaList()
    {
        Map<String, List<String>> declarations = new HashMap<>();
        declarations.put("test.b", List.of(
            "--enable-native-access=${module}",
            "--enable-native-access=ALL-UNNAMED"));
        declarations.put("test.a", List.of(
            "--add-opens=java.base/java.lang=${module}",
            "--enable-native-access=${module}"));

        assertThat(ZpmJvmOptions.merge(declarations), contains(
            "--add-opens=java.base/java.lang=test.a",
            "--enable-native-access=test.a,test.b,ALL-UNNAMED"));
    }

    @Test
    public void shouldAcceptAllUnnamedValue()
    {
        List<String> options = ZpmJvmOptions.merge(Map.of(
            "test.a", List.of("--add-opens=java.base/jdk.internal.misc=ALL-UNNAMED")));

        assertThat(options, contains("--add-opens=java.base/jdk.internal.misc=ALL-UNNAMED"));
    }

    @Test
    public void shouldIgnoreBlankLinesAndComments()
    {
        List<String> options = ZpmJvmOptions.merge(Map.of(
            "test.a", List.of(
                "# opens the package to the module",
                "",
                "  --add-opens=java.base/java.lang=${module}  ")));

        assertThat(options, contains("--add-opens=java.base/java.lang=test.a"));
    }

    @Test
    public void shouldYieldNothingWithoutDeclarations()
    {
        assertThat(ZpmJvmOptions.merge(Map.of()), empty());
        assertThat(ZpmJvmOptions.merge(Map.of("test.a", List.of())), empty());
    }

    @Test
    public void shouldRejectUnsupportedOptionNamingTheModule()
    {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
            ZpmJvmOptions.merge(Map.of("test.a", List.of("-Dfoo=bar"))));

        assertThat(ex.getMessage(), containsString("test.a"));
        assertThat(ex.getMessage(), containsString("-Dfoo=bar"));
    }

    @Test
    public void shouldRejectOptionWithoutEqualsForm()
    {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
            ZpmJvmOptions.merge(Map.of("test.a", List.of("--add-opens java.base/java.lang=ALL-UNNAMED"))));

        assertThat(ex.getMessage(), containsString("test.a"));
    }

    @Test
    public void shouldRejectOtherModuleOptions()
    {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
            ZpmJvmOptions.merge(Map.of("test.a", List.of("--add-reads=test.a=ALL-UNNAMED"))));

        assertThat(ex.getMessage(), containsString("--add-reads=test.a=ALL-UNNAMED"));
    }

    @Test
    public void shouldReadDescriptorOfModulesThatStayInTheImage() throws IOException
    {
        Path jar = jar("opens", "--add-opens=java.base/java.lang=${module}\n");
        ZpmModule module = new ZpmModule(ModuleDescriptor.newModule("test.opens").build(), artifact("opens", jar));
        List<String> warnings = new ArrayList<>();

        List<String> options = collect(module, warnings);

        assertThat(options, contains("--add-opens=java.base/java.lang=test.opens"));
        assertThat(warnings, empty());
    }

    @Test
    public void shouldReadNothingFromJarWithoutDescriptor() throws IOException
    {
        Path jar = jar("plain", null);
        ZpmModule module = new ZpmModule(ModuleDescriptor.newModule("test.plain").build(), artifact("plain", jar));
        List<String> warnings = new ArrayList<>();

        assertThat(collect(module, warnings), empty());
        assertThat(warnings, empty());
    }

    @Test
    public void shouldIgnoreAndWarnForDelegatedModules() throws IOException
    {
        Path jar = jar("delegated", "--add-opens=java.base/java.lang=${module}\n");
        ZpmModule module = new ZpmModule(artifact("delegated", jar));
        List<String> warnings = new ArrayList<>();

        List<String> options = collect(module, warnings);

        assertThat(options, empty());
        assertThat(warnings, hasSize(1));
        assertThat(warnings.get(0), containsString("test:delegated:1.0"));
    }

    @Test
    public void shouldWarnForModulesDelegatedAfterTheyWereRead() throws IOException
    {
        Path jar = jar("merged", "--add-opens=java.base/java.lang=${module}\n");
        ZpmModule module = new ZpmModule(ModuleDescriptor.newModule("test.merged").build(), artifact("merged", jar));
        Map<ZpmModule, List<String>> declared = ZpmJvmOptions.read(List.of(module));
        List<String> warnings = new ArrayList<>();

        module.paths.clear();
        module.delegating = true;

        assertThat(ZpmJvmOptions.collect(declared, List.of(module), warnings::add), empty());
        assertThat(warnings, hasSize(1));
        assertThat(warnings.get(0), containsString("test:merged:1.0"));
    }

    private List<String> collect(
        ZpmModule module,
        List<String> warnings) throws IOException
    {
        return ZpmJvmOptions.collect(ZpmJvmOptions.read(List.of(module)), List.of(module), warnings::add);
    }

    private ZpmArtifact artifact(
        String artifactId,
        Path jar)
    {
        return new ZpmArtifact(new ZpmArtifactId("test", artifactId, "1.0"), jar, Set.of());
    }

    private Path jar(
        String artifactId,
        String descriptor) throws IOException
    {
        Path path = folder.newFile(String.format("%s.jar", artifactId)).toPath();
        try (OutputStream out = Files.newOutputStream(path);
             JarOutputStream jar = new JarOutputStream(out, new Manifest()))
        {
            if (descriptor != null)
            {
                jar.putNextEntry(new JarEntry(ZpmJvmOptions.DESCRIPTOR));
                jar.write(descriptor.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                jar.closeEntry();
            }
        }
        return path;
    }
}
