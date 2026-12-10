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
package io.aklivity.zilla.runtime.binding.mcp.kafka.internal.config.composite;

import static io.aklivity.zilla.config.engine.KindConfig.CACHE_CLIENT;
import static io.aklivity.zilla.config.engine.KindConfig.CACHE_SERVER;
import static io.aklivity.zilla.config.engine.KindConfig.CLIENT;

import java.util.List;

import io.aklivity.zilla.config.binding.kafka.KafkaOptionsConfig;
import io.aklivity.zilla.config.binding.kafka.KafkaOptionsConfigBuilder;
import io.aklivity.zilla.config.binding.kafka.KafkaServerConfig;
import io.aklivity.zilla.config.binding.mcp.kafka.McpKafkaOptionsConfig;
import io.aklivity.zilla.config.binding.tcp.TcpOptionsConfig;
import io.aklivity.zilla.config.binding.tls.TlsOptionsConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.NamespaceConfig;
import io.aklivity.zilla.config.engine.NamespaceConfigBuilder;
import io.aklivity.zilla.runtime.binding.mcp.kafka.internal.config.McpKafkaCompositeConfig;
import io.aklivity.zilla.runtime.engine.EngineContext;

public final class McpKafkaClientGenerator
{
    private static final String KAFKA_TYPE_NAME = "kafka";
    private static final String TCP_TYPE_NAME = "tcp";
    private static final String TLS_TYPE_NAME = "tls";

    private static final String CACHE_CLIENT_NAME = "kafka_cache_client0";
    private static final String CACHE_SERVER_NAME = "kafka_cache_server0";
    private static final String KAFKA_CLIENT_NAME = "kafka_client0";
    private static final String TLS_CLIENT_NAME = "tls_client0";
    private static final String TCP_CLIENT_NAME = "tcp_client0";

    private final String cacheClientExit;
    private final String clientExit;

    public McpKafkaClientGenerator(
        String cacheClientExit,
        String clientExit)
    {
        this.cacheClientExit = cacheClientExit;
        this.clientExit = clientExit;
    }

    public McpKafkaCompositeConfig generate(
        BindingConfig binding,
        EngineContext context)
    {
        McpKafkaOptionsConfig options = (McpKafkaOptionsConfig) binding.options;
        boolean secure = options.tls != null
            ? options.tls
            : options.authorization != null || binding.vault != null;

        NamespaceConfig namespace = NamespaceConfig.builder()
            .name("%s/mcp-kafka".formatted(binding.qname))
            .inject(n -> injectKafkaCache(n, options))
            .inject(n -> injectKafkaClient(n, options, secure))
            .inject(n -> injectTlsClient(n, binding, secure))
            .inject(n -> injectTcpClient(n, options))
            .build();

        long exitId = cacheClientExit != null && !cacheClientExit.isBlank()
            ? binding.resolveId.applyAsLong(cacheClientExit)
            : namespace.bindings.stream()
                .filter(b -> CACHE_CLIENT_NAME.equals(b.name))
                .mapToLong(b -> context.supplyBindingId(namespace, b))
                .findFirst()
                .orElseThrow();

        long clientExitId = clientExit != null && !clientExit.isBlank()
            ? binding.resolveId.applyAsLong(clientExit)
            : namespace.bindings.stream()
                .filter(b -> KAFKA_CLIENT_NAME.equals(b.name))
                .mapToLong(b -> context.supplyBindingId(namespace, b))
                .findFirst()
                .orElseThrow();

        return new McpKafkaCompositeConfig(List.of(namespace), exitId, clientExitId);
    }

    private <C> NamespaceConfigBuilder<C> injectKafkaCache(
        NamespaceConfigBuilder<C> namespace,
        McpKafkaOptionsConfig options)
    {
        return namespace
            .binding()
                .name(CACHE_CLIENT_NAME)
                .type(KAFKA_TYPE_NAME)
                .kind(CACHE_CLIENT)
                .options(KafkaOptionsConfig::builder)
                    .inject(o -> injectKafkaTopics(o, options))
                    .build()
                .exit(CACHE_SERVER_NAME)
                .build()
            .binding()
                .name(CACHE_SERVER_NAME)
                .type(KAFKA_TYPE_NAME)
                .kind(CACHE_SERVER)
                .options(KafkaOptionsConfig::builder)
                    .inject(o -> injectKafkaTopics(o, options))
                    .build()
                .exit(KAFKA_CLIENT_NAME)
                .build();
    }

    private <C> KafkaOptionsConfigBuilder<C> injectKafkaTopics(
        KafkaOptionsConfigBuilder<C> options,
        McpKafkaOptionsConfig mcpOptions)
    {
        if (mcpOptions.topics != null)
        {
            mcpOptions.topics.forEach(options::topic);
        }

        return options;
    }

    private <C> NamespaceConfigBuilder<C> injectKafkaClient(
        NamespaceConfigBuilder<C> namespace,
        McpKafkaOptionsConfig options,
        boolean secure)
    {
        return namespace
            .binding()
                .name(KAFKA_CLIENT_NAME)
                .type(KAFKA_TYPE_NAME)
                .kind(CLIENT)
                .options(KafkaOptionsConfig::builder)
                    .inject(o -> injectKafkaServers(o, options))
                    .inject(o -> injectKafkaAuthorization(o, options))
                    .build()
                .exit(secure ? TLS_CLIENT_NAME : TCP_CLIENT_NAME)
                .build();
    }

    private <C> NamespaceConfigBuilder<C> injectTlsClient(
        NamespaceConfigBuilder<C> namespace,
        BindingConfig binding,
        boolean secure)
    {
        if (secure)
        {
            namespace
                .binding()
                    .name(TLS_CLIENT_NAME)
                    .type(TLS_TYPE_NAME)
                    .kind(CLIENT)
                    .options(TlsOptionsConfig::builder)
                        .build()
                    .vault(binding.qvault)
                    .exit(TCP_CLIENT_NAME)
                    .build();
        }

        return namespace;
    }

    private <C> KafkaOptionsConfigBuilder<C> injectKafkaServers(
        KafkaOptionsConfigBuilder<C> options,
        McpKafkaOptionsConfig mcpOptions)
    {
        mcpOptions.servers.forEach(s -> options
            .server()
                .host(s.host)
                .port(s.port)
                .build());

        return options;
    }

    private <C> KafkaOptionsConfigBuilder<C> injectKafkaAuthorization(
        KafkaOptionsConfigBuilder<C> options,
        McpKafkaOptionsConfig mcpOptions)
    {
        if (mcpOptions.authorization != null)
        {
            options.authorization(mcpOptions.authorization);
        }

        return options;
    }

    private <C> NamespaceConfigBuilder<C> injectTcpClient(
        NamespaceConfigBuilder<C> namespace,
        McpKafkaOptionsConfig options)
    {
        KafkaServerConfig server = options.servers.get(0);

        return namespace
            .binding()
                .name(TCP_CLIENT_NAME)
                .type(TCP_TYPE_NAME)
                .kind(CLIENT)
                .options(TcpOptionsConfig::builder)
                    .host(server.host)
                    .ports(new int[] { server.port })
                    .build()
                .build();
    }
}
