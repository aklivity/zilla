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
package io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior;

import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.ZillaExtensionKind.ABORT;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.ZillaExtensionKind.BEGIN;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.ZillaExtensionKind.CHALLENGE;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.ZillaExtensionKind.DATA;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.ZillaExtensionKind.END;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.ZillaExtensionKind.FLUSH;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.ZillaExtensionKind.REDIRECT;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.ZillaExtensionKind.RESET;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.ADVISORY_CHALLENGE;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.ADVISORY_FLUSH;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.ADVISORY_REDIRECT;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.CONFIG_ABORT_EXT;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.CONFIG_BEGIN_EXT;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.CONFIG_DATA_EMPTY;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.CONFIG_DATA_EXT;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.CONFIG_DATA_NULL;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.CONFIG_END_EXT;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.CONFIG_RESET_EXT;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.OPTION_ACK;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.OPTION_AFFINITY;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.OPTION_CREDIT;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.OPTION_DEFERRED;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.OPTION_FLAGS;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.OPTION_PADDING;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.ZillaTypeSystem.OPTION_WINDOW;
import static java.util.Collections.unmodifiableMap;
import static java.util.stream.Collectors.toList;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import org.jboss.netty.channel.ChannelHandler;

import io.aklivity.k3po.runtime.driver.internal.behavior.BehaviorSystemSpi;
import io.aklivity.k3po.runtime.driver.internal.behavior.ReadAdviseFactory;
import io.aklivity.k3po.runtime.driver.internal.behavior.ReadAdvisedFactory;
import io.aklivity.k3po.runtime.driver.internal.behavior.ReadConfigFactory;
import io.aklivity.k3po.runtime.driver.internal.behavior.ReadOptionFactory;
import io.aklivity.k3po.runtime.driver.internal.behavior.WriteAdviseFactory;
import io.aklivity.k3po.runtime.driver.internal.behavior.WriteAdvisedFactory;
import io.aklivity.k3po.runtime.driver.internal.behavior.WriteConfigFactory;
import io.aklivity.k3po.runtime.driver.internal.behavior.WriteOptionFactory;
import io.aklivity.k3po.runtime.driver.internal.behavior.handler.codec.ChannelDecoder;
import io.aklivity.k3po.runtime.driver.internal.behavior.handler.codec.ChannelEncoder;
import io.aklivity.k3po.runtime.driver.internal.behavior.handler.codec.MessageDecoder;
import io.aklivity.k3po.runtime.driver.internal.behavior.handler.codec.MessageEncoder;
import io.aklivity.k3po.runtime.driver.internal.behavior.handler.command.ReadAdviseHandler;
import io.aklivity.k3po.runtime.driver.internal.behavior.handler.command.WriteAdviseHandler;
import io.aklivity.k3po.runtime.driver.internal.behavior.handler.command.WriteConfigHandler;
import io.aklivity.k3po.runtime.driver.internal.behavior.handler.event.ReadAdvisedHandler;
import io.aklivity.k3po.runtime.driver.internal.behavior.handler.event.WriteAdvisedHandler;
import io.aklivity.k3po.runtime.driver.internal.behavior.visitor.GenerateConfigurationVisitor.State;
import io.aklivity.k3po.runtime.lang.internal.RegionInfo;
import io.aklivity.k3po.runtime.lang.internal.ast.AstReadAdviseNode;
import io.aklivity.k3po.runtime.lang.internal.ast.AstReadAdvisedNode;
import io.aklivity.k3po.runtime.lang.internal.ast.AstReadConfigNode;
import io.aklivity.k3po.runtime.lang.internal.ast.AstReadOptionNode;
import io.aklivity.k3po.runtime.lang.internal.ast.AstWriteAdviseNode;
import io.aklivity.k3po.runtime.lang.internal.ast.AstWriteAdvisedNode;
import io.aklivity.k3po.runtime.lang.internal.ast.AstWriteConfigNode;
import io.aklivity.k3po.runtime.lang.internal.ast.AstWriteOptionNode;
import io.aklivity.k3po.runtime.lang.internal.ast.matcher.AstValueMatcher;
import io.aklivity.k3po.runtime.lang.internal.ast.value.AstExpressionValue;
import io.aklivity.k3po.runtime.lang.internal.ast.value.AstLiteralByteValue;
import io.aklivity.k3po.runtime.lang.internal.ast.value.AstLiteralBytesValue;
import io.aklivity.k3po.runtime.lang.internal.ast.value.AstLiteralIntegerValue;
import io.aklivity.k3po.runtime.lang.internal.ast.value.AstLiteralLongValue;
import io.aklivity.k3po.runtime.lang.internal.ast.value.AstLiteralShortValue;
import io.aklivity.k3po.runtime.lang.internal.ast.value.AstLiteralTextValue;
import io.aklivity.k3po.runtime.lang.internal.ast.value.AstLiteralURIValue;
import io.aklivity.k3po.runtime.lang.internal.ast.value.AstValue;
import io.aklivity.k3po.runtime.lang.types.StructuredTypeInfo;
import io.aklivity.k3po.runtime.lang.types.TypeInfo;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.ReadAbortExtHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.ReadAckOptionHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.ReadAffinityOptionHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.ReadBeginExtHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.ReadCreditOptionHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.ReadDataExtHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.ReadEmptyDataHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.ReadEndExtHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.ReadFlagsOptionHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.ReadNullDataHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.ReadPaddingOptionHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.ReadWindowOptionHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.WriteAbortedExtHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.WriteDeferredOptionHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.WriteEmptyDataHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.WriteFlagsOptionHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.WriteNullDataHandler;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.ZillaExtensionDecoder;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.handler.ZillaExtensionEncoder;

public class ZillaBehaviorSystem implements BehaviorSystemSpi
{
    private final Map<TypeInfo<?>, ReadOptionFactory> readOptionFactories;
    private final Map<TypeInfo<?>, WriteOptionFactory> writeOptionFactories;

    private final Map<StructuredTypeInfo, ReadConfigFactory> readConfigFactories;
    private final Map<StructuredTypeInfo, WriteConfigFactory> writeConfigFactories;

    private final Map<StructuredTypeInfo, ReadAdviseFactory> readAdviseFactories;
    private final Map<StructuredTypeInfo, WriteAdviseFactory> writeAdviseFactories;

    private final Map<StructuredTypeInfo, ReadAdvisedFactory> readAdvisedFactories;
    private final Map<StructuredTypeInfo, WriteAdvisedFactory> writeAdvisedFactories;

    public ZillaBehaviorSystem()
    {
        Map<TypeInfo<?>, ReadOptionFactory> readOptionFactories = new LinkedHashMap<>();
        readOptionFactories.put(OPTION_FLAGS, ZillaBehaviorSystem::newReadFlagsHandler);
        readOptionFactories.put(OPTION_ACK, ZillaBehaviorSystem::newReadAckHandler);
        readOptionFactories.put(OPTION_WINDOW, ZillaBehaviorSystem::newReadWindowHandler);
        readOptionFactories.put(OPTION_AFFINITY, ZillaBehaviorSystem::newReadAffinityHandler);
        readOptionFactories.put(OPTION_CREDIT, ZillaBehaviorSystem::newReadCreditHandler);
        readOptionFactories.put(OPTION_PADDING, ZillaBehaviorSystem::newReadPaddingHandler);
        this.readOptionFactories = unmodifiableMap(readOptionFactories);

        Map<TypeInfo<?>, WriteOptionFactory> writeOptionsFactories = new LinkedHashMap<>();
        writeOptionsFactories.put(OPTION_FLAGS, ZillaBehaviorSystem::newWriteFlagsHandler);
        writeOptionsFactories.put(OPTION_DEFERRED, ZillaBehaviorSystem::newWriteDeferredHandler);
        this.writeOptionFactories = unmodifiableMap(writeOptionsFactories);

        Map<StructuredTypeInfo, ReadConfigFactory> readConfigFactories = new LinkedHashMap<>();
        readConfigFactories.put(CONFIG_BEGIN_EXT, ZillaBehaviorSystem::newReadBeginExtHandler);
        readConfigFactories.put(CONFIG_DATA_EMPTY, ZillaBehaviorSystem::newReadEmptyDataHandler);
        readConfigFactories.put(CONFIG_DATA_EXT, ZillaBehaviorSystem::newReadDataExtHandler);
        readConfigFactories.put(CONFIG_DATA_NULL, ZillaBehaviorSystem::newReadNullDataHandler);
        readConfigFactories.put(CONFIG_ABORT_EXT, ZillaBehaviorSystem::newReadAbortExtHandler);
        readConfigFactories.put(CONFIG_END_EXT, ZillaBehaviorSystem::newReadEndExtHandler);
        readConfigFactories.put(CONFIG_RESET_EXT, ZillaBehaviorSystem::newReadResetExtHandler);
        this.readConfigFactories = unmodifiableMap(readConfigFactories);

        Map<StructuredTypeInfo, WriteConfigFactory> writeConfigFactories = new LinkedHashMap<>();
        writeConfigFactories.put(CONFIG_BEGIN_EXT, ZillaBehaviorSystem::newWriteBeginExtHandler);
        writeConfigFactories.put(CONFIG_DATA_EMPTY, ZillaBehaviorSystem::newWriteEmptyDataHandler);
        writeConfigFactories.put(CONFIG_DATA_NULL, ZillaBehaviorSystem::newWriteNullDataHandler);
        writeConfigFactories.put(CONFIG_DATA_EXT, ZillaBehaviorSystem::newWriteDataExtHandler);
        writeConfigFactories.put(CONFIG_ABORT_EXT, ZillaBehaviorSystem::newWriteAbortExtHandler);
        writeConfigFactories.put(CONFIG_END_EXT, ZillaBehaviorSystem::newWriteEndExtHandler);
        writeConfigFactories.put(CONFIG_RESET_EXT, ZillaBehaviorSystem::newWriteResetExtHandler);
        this.writeConfigFactories = unmodifiableMap(writeConfigFactories);

        Map<StructuredTypeInfo, ReadAdviseFactory> readAdviseFactories = new LinkedHashMap<>();
        readAdviseFactories.put(ADVISORY_CHALLENGE, ZillaBehaviorSystem::newReadAdviseChallengeHandler);
        readAdviseFactories.put(ADVISORY_REDIRECT, ZillaBehaviorSystem::newReadAdviseRedirectHandler);
        this.readAdviseFactories = unmodifiableMap(readAdviseFactories);

        Map<StructuredTypeInfo, WriteAdvisedFactory> writeAdvisedFactories = new LinkedHashMap<>();
        writeAdvisedFactories.put(ADVISORY_CHALLENGE, ZillaBehaviorSystem::newWriteAdvisedChallengeHandler);
        writeAdvisedFactories.put(ADVISORY_REDIRECT, ZillaBehaviorSystem::newWriteAdvisedRedirectHandler);
        this.writeAdvisedFactories = unmodifiableMap(writeAdvisedFactories);

        Map<StructuredTypeInfo, WriteAdviseFactory> writeAdviseFactories = new LinkedHashMap<>();
        writeAdviseFactories.put(ADVISORY_FLUSH, ZillaBehaviorSystem::newWriteAdviseFlushHandler);
        this.writeAdviseFactories = unmodifiableMap(writeAdviseFactories);

        Map<StructuredTypeInfo, ReadAdvisedFactory> readAdvisedFactories = new LinkedHashMap<>();
        readAdvisedFactories.put(ADVISORY_FLUSH, ZillaBehaviorSystem::newReadAdvisedFlushHandler);
        this.readAdvisedFactories = unmodifiableMap(readAdvisedFactories);

        final Set<StructuredTypeInfo> readAdviseKeys = readAdviseFactories.keySet();
        final Set<StructuredTypeInfo> writeAdviseKeys = writeAdviseFactories.keySet();
        assert Objects.equals(readAdviseKeys, writeAdvisedFactories.keySet());
        assert Objects.equals(writeAdviseKeys, readAdvisedFactories.keySet());
    }

    @Override
    public Set<StructuredTypeInfo> getReadConfigTypes()
    {
        return readConfigFactories.keySet();
    }

    @Override
    public Set<StructuredTypeInfo> getWriteConfigTypes()
    {
        return writeConfigFactories.keySet();
    }

    @Override
    public ReadConfigFactory readConfigFactory(
        StructuredTypeInfo configType)
    {
        return readConfigFactories.get(configType);
    }

    @Override
    public WriteConfigFactory writeConfigFactory(
        StructuredTypeInfo configType)
    {
        return writeConfigFactories.get(configType);
    }

    @Override
    public Set<TypeInfo<?>> getReadOptionTypes()
    {
        return readOptionFactories.keySet();
    }

    @Override
    public Set<TypeInfo<?>> getWriteOptionTypes()
    {
        return writeOptionFactories.keySet();
    }

    @Override
    public ReadOptionFactory readOptionFactory(
        TypeInfo<?> optionType)
    {
        return readOptionFactories.get(optionType);
    }

    @Override
    public WriteOptionFactory writeOptionFactory(
        TypeInfo<?> optionType)
    {
        return writeOptionFactories.get(optionType);
    }

    @Override
    public Set<StructuredTypeInfo> getReadAdvisoryTypes()
    {
        return readAdviseFactories.keySet();
    }

    @Override
    public Set<StructuredTypeInfo> getWriteAdvisoryTypes()
    {
        return writeAdviseFactories.keySet();
    }

    @Override
    public ReadAdviseFactory readAdviseFactory(
        StructuredTypeInfo advisoryType)
    {
        return readAdviseFactories.get(advisoryType);
    }

    @Override
    public ReadAdvisedFactory readAdvisedFactory(
        StructuredTypeInfo advisoryType)
    {
        return readAdvisedFactories.get(advisoryType);
    }

    @Override
    public WriteAdviseFactory writeAdviseFactory(
        StructuredTypeInfo advisoryType)
    {
        return writeAdviseFactories.get(advisoryType);
    }

    @Override
    public WriteAdvisedFactory writeAdvisedFactory(
        StructuredTypeInfo advisoryType)
    {
        return writeAdvisedFactories.get(advisoryType);
    }

    private static ChannelHandler newReadFlagsHandler(
        AstReadOptionNode node)
    {
        AstValue<?> flagsValue = node.getOptionValue();
        int value = flagsValue.accept(new GenerateFlagsOptionValueVisitor(), null);
        ReadFlagsOptionHandler handler = new ReadFlagsOptionHandler(value);
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static ChannelHandler newWriteFlagsHandler(
        AstWriteOptionNode node)
    {
        AstValue<?> flagsValue = node.getOptionValue();
        int value = flagsValue.accept(new GenerateFlagsOptionValueVisitor(), null);
        WriteFlagsOptionHandler handler = new WriteFlagsOptionHandler(value);
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static ChannelHandler newWriteDeferredHandler(
        AstWriteOptionNode node)
    {
        AstValue<?> deferredValue = node.getOptionValue();
        int value = deferredValue.accept(new GenerateAckOptionValueVisitor(), null);
        WriteDeferredOptionHandler handler = new WriteDeferredOptionHandler(value);
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static ChannelHandler newReadAckHandler(
            AstReadOptionNode node)
    {
        AstValue<?> ackValue = node.getOptionValue();
        int value = ackValue.accept(new GenerateAckOptionValueVisitor(), null);
        ReadAckOptionHandler handler = new ReadAckOptionHandler(value);
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static ChannelHandler newReadWindowHandler(
            AstReadOptionNode node)
    {
        AstValue<?> windowValue = node.getOptionValue();
        int value = windowValue.accept(new GenerateAckOptionValueVisitor(), null);
        ReadWindowOptionHandler handler = new ReadWindowOptionHandler(value);
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static ChannelHandler newReadPaddingHandler(
        AstReadOptionNode node)
    {
        AstValue<?> paddingValue = node.getOptionValue();
        int value = paddingValue.accept(new GenerateAckOptionValueVisitor(), null);
        ReadPaddingOptionHandler handler = new ReadPaddingOptionHandler(value);
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static ChannelHandler newReadCreditHandler(
        AstReadOptionNode node)
    {
        AstValue<?> creditValue = node.getOptionValue();
        int value = creditValue.accept(new GenerateAckOptionValueVisitor(), null);
        ReadCreditOptionHandler handler = new ReadCreditOptionHandler(value);
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static ChannelHandler newReadAffinityHandler(
        AstReadOptionNode node)
    {
        AstValue<?> affinityValue = node.getOptionValue();
        long value = affinityValue.accept(new GenerateAffinityOptionValueVisitor(), null);
        ReadAffinityOptionHandler handler = new ReadAffinityOptionHandler(value);
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static ReadBeginExtHandler newReadBeginExtHandler(
        AstReadConfigNode node,
        Function<AstValueMatcher, MessageDecoder> decoderFactory)
    {
        RegionInfo regionInfo = node.getRegionInfo();
        StructuredTypeInfo type = node.getType();
        List<MessageDecoder> decoders = node.getMatchers().stream().map(decoderFactory).collect(toList());

        ChannelDecoder decoder = new ZillaExtensionDecoder(BEGIN, type, decoders);
        ReadBeginExtHandler handler = new ReadBeginExtHandler(decoder);
        handler.setRegionInfo(regionInfo);
        return handler;
    }

    private static ReadDataExtHandler newReadDataExtHandler(
        AstReadConfigNode node,
        Function<AstValueMatcher, MessageDecoder> decoderFactory)
    {
        RegionInfo regionInfo = node.getRegionInfo();
        StructuredTypeInfo type = node.getType();
        List<MessageDecoder> decoders = node.getMatchers().stream().map(decoderFactory).collect(toList());

        ChannelDecoder decoder = new ZillaExtensionDecoder(DATA, type, decoders);
        ReadDataExtHandler handler = new ReadDataExtHandler(decoder);
        handler.setRegionInfo(regionInfo);
        return handler;
    }

    private static ReadEmptyDataHandler newReadEmptyDataHandler(
        AstReadConfigNode node,
        Function<AstValueMatcher, MessageDecoder> decoderFactory)
    {
        RegionInfo regionInfo = node.getRegionInfo();
        ReadEmptyDataHandler handler = new ReadEmptyDataHandler();
        handler.setRegionInfo(regionInfo);
        return handler;
    }

    private static ChannelHandler newReadNullDataHandler(
        AstReadConfigNode node,
        Function<AstValueMatcher, MessageDecoder> decoderFactory)
    {
        RegionInfo regionInfo = node.getRegionInfo();
        ReadNullDataHandler handler = new ReadNullDataHandler();
        handler.setRegionInfo(regionInfo);
        return handler;
    }

    private static ReadAbortExtHandler newReadAbortExtHandler(
        AstReadConfigNode node,
        Function<AstValueMatcher, MessageDecoder> decoderFactory)
    {
        RegionInfo regionInfo = node.getRegionInfo();
        StructuredTypeInfo type = node.getType();
        List<MessageDecoder> decoders = node.getMatchers().stream().map(decoderFactory).collect(toList());

        ChannelDecoder decoder = new ZillaExtensionDecoder(ABORT, type, decoders);
        ReadAbortExtHandler handler = new ReadAbortExtHandler(decoder);
        handler.setRegionInfo(regionInfo);
        return handler;
    }

    private static ReadEndExtHandler newReadEndExtHandler(
        AstReadConfigNode node,
        Function<AstValueMatcher, MessageDecoder> decoderFactory)
    {
        RegionInfo regionInfo = node.getRegionInfo();
        StructuredTypeInfo type = node.getType();
        List<MessageDecoder> decoders = node.getMatchers().stream().map(decoderFactory).collect(toList());

        ChannelDecoder decoder = new ZillaExtensionDecoder(END, type, decoders);
        ReadEndExtHandler handler = new ReadEndExtHandler(decoder);
        handler.setRegionInfo(regionInfo);
        return handler;
    }

    private static WriteAbortedExtHandler newReadResetExtHandler(
            AstReadConfigNode node,
            Function<AstValueMatcher, MessageDecoder> decoderFactory)
    {
        RegionInfo regionInfo = node.getRegionInfo();
        StructuredTypeInfo type = node.getType();
        List<MessageDecoder> decoders = node.getMatchers().stream().map(decoderFactory).collect(toList());

        ChannelDecoder decoder = new ZillaExtensionDecoder(RESET, type, decoders);
        WriteAbortedExtHandler handler = new WriteAbortedExtHandler(decoder);
        handler.setRegionInfo(regionInfo);
        return handler;
    }

    private static WriteConfigHandler newWriteBeginExtHandler(
        AstWriteConfigNode node,
        Function<AstValue<?>, MessageEncoder> encoderFactory)
    {
        StructuredTypeInfo type = node.getType();
        List<MessageEncoder> encoders = node.getValues().stream().map(encoderFactory).collect(toList());

        ChannelEncoder encoder = new ZillaExtensionEncoder(BEGIN, type, encoders);
        WriteConfigHandler handler = new WriteConfigHandler(encoder);
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static WriteConfigHandler newWriteDataExtHandler(
        AstWriteConfigNode node,
        Function<AstValue<?>, MessageEncoder> encoderFactory)
    {
        StructuredTypeInfo type = node.getType();
        List<MessageEncoder> encoders = node.getValues().stream().map(encoderFactory).collect(toList());

        ChannelEncoder encoder = new ZillaExtensionEncoder(DATA, type, encoders);
        WriteConfigHandler handler = new WriteConfigHandler(encoder);
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static WriteEmptyDataHandler newWriteEmptyDataHandler(
        AstWriteConfigNode node,
        Function<AstValue<?>, MessageEncoder> encoderFactory)
    {
        WriteEmptyDataHandler handler = new WriteEmptyDataHandler();
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static WriteNullDataHandler newWriteNullDataHandler(
        AstWriteConfigNode node,
        Function<AstValue<?>, MessageEncoder> encoderFactory)
    {
        WriteNullDataHandler handler = new WriteNullDataHandler();
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static WriteConfigHandler newWriteAbortExtHandler(
        AstWriteConfigNode node,
        Function<AstValue<?>, MessageEncoder> encoderFactory)
    {
        StructuredTypeInfo type = node.getType();
        List<MessageEncoder> encoders = node.getValues().stream().map(encoderFactory).collect(toList());

        ChannelEncoder encoder = new ZillaExtensionEncoder(ABORT, type, encoders);
        WriteConfigHandler handler = new WriteConfigHandler(encoder);
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static WriteConfigHandler newWriteEndExtHandler(
        AstWriteConfigNode node,
        Function<AstValue<?>, MessageEncoder> encoderFactory)
    {
        StructuredTypeInfo type = node.getType();
        List<MessageEncoder> encoders = node.getValues().stream().map(encoderFactory).collect(toList());

        ChannelEncoder encoder = new ZillaExtensionEncoder(END, type, encoders);
        WriteConfigHandler handler = new WriteConfigHandler(encoder);
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static WriteConfigHandler newWriteResetExtHandler(
            AstWriteConfigNode node,
            Function<AstValue<?>, MessageEncoder> encoderFactory)
    {
        StructuredTypeInfo type = node.getType();
        List<MessageEncoder> encoders = node.getValues().stream().map(encoderFactory).collect(toList());

        ChannelEncoder encoder = new ZillaExtensionEncoder(RESET, type, encoders);
        WriteConfigHandler handler = new WriteConfigHandler(encoder);
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static WriteAdviseHandler newWriteAdviseFlushHandler(
        AstWriteAdviseNode node,
        Function<AstValue<?>, MessageEncoder> encoderFactory)
    {
        StructuredTypeInfo type = node.getType();
        List<MessageEncoder> encoders = node.getValues().stream().map(encoderFactory).collect(toList());

        ChannelEncoder encoder = new ZillaExtensionEncoder(FLUSH, type, encoders);
        WriteAdviseHandler handler = new WriteAdviseHandler(ADVISORY_FLUSH, encoder);
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static ReadAdvisedHandler newReadAdvisedFlushHandler(
        AstReadAdvisedNode node,
        Function<AstValueMatcher, MessageDecoder> decoderFactory)
    {
        RegionInfo regionInfo = node.getRegionInfo();
        StructuredTypeInfo type = node.getType();
        List<MessageDecoder> decoders = node.getMatchers().stream().map(decoderFactory).collect(toList());

        ChannelDecoder decoder = new ZillaExtensionDecoder(FLUSH, type, decoders);
        ReadAdvisedHandler handler = new ReadAdvisedHandler(ADVISORY_FLUSH, decoder);
        handler.setRegionInfo(regionInfo);
        return handler;
    }

    private static ReadAdviseHandler newReadAdviseChallengeHandler(
        AstReadAdviseNode node,
        Function<AstValue<?>, MessageEncoder> encoderFactory)
    {
        StructuredTypeInfo type = node.getType();
        List<MessageEncoder> encoders = node.getValues().stream().map(encoderFactory).collect(toList());

        ChannelEncoder encoder = new ZillaExtensionEncoder(CHALLENGE, type, encoders);
        ReadAdviseHandler handler = new ReadAdviseHandler(ADVISORY_CHALLENGE, encoder);
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static WriteAdvisedHandler newWriteAdvisedChallengeHandler(
        AstWriteAdvisedNode node,
        Function<AstValueMatcher, MessageDecoder> decoderFactory)
    {
        RegionInfo regionInfo = node.getRegionInfo();
        StructuredTypeInfo type = node.getType();
        List<MessageDecoder> decoders = node.getMatchers().stream().map(decoderFactory).collect(toList());

        ChannelDecoder decoder = new ZillaExtensionDecoder(CHALLENGE, type, decoders);
        WriteAdvisedHandler handler = new WriteAdvisedHandler(ADVISORY_CHALLENGE, decoder);
        handler.setRegionInfo(regionInfo);
        return handler;
    }

    private static ReadAdviseHandler newReadAdviseRedirectHandler(
        AstReadAdviseNode node,
        Function<AstValue<?>, MessageEncoder> encoderFactory)
    {
        StructuredTypeInfo type = node.getType();
        List<MessageEncoder> encoders = node.getValues().stream().map(encoderFactory).collect(toList());

        ChannelEncoder encoder = new ZillaExtensionEncoder(REDIRECT, type, encoders);
        ReadAdviseHandler handler = new ReadAdviseHandler(ADVISORY_REDIRECT, encoder);
        handler.setRegionInfo(node.getRegionInfo());
        return handler;
    }

    private static WriteAdvisedHandler newWriteAdvisedRedirectHandler(
        AstWriteAdvisedNode node,
        Function<AstValueMatcher, MessageDecoder> decoderFactory)
    {
        RegionInfo regionInfo = node.getRegionInfo();
        StructuredTypeInfo type = node.getType();
        List<MessageDecoder> decoders = node.getMatchers().stream().map(decoderFactory).collect(toList());

        ChannelDecoder decoder = new ZillaExtensionDecoder(REDIRECT, type, decoders);
        WriteAdvisedHandler handler = new WriteAdvisedHandler(ADVISORY_REDIRECT, decoder);
        handler.setRegionInfo(regionInfo);
        return handler;
    }

    private static final class GenerateFlagsOptionValueVisitor implements AstValue.Visitor<Integer, State>
    {
        @Override
        public Integer visit(
            AstExpressionValue<?> value,
            State state)
        {
            return (int) value.getValue();
        }

        @Override
        public Integer visit(
            AstLiteralTextValue value,
            State state)
        {
            int flagValue = 0;
            String literal = value.getValue();
            String[] flags = literal.split("\\s+");
            for (String flag : flags)
            {
                switch (flag)
                {
                case "init":
                    flagValue |= 2;
                    break;
                case "fin":
                    flagValue |= 1;
                    break;
                case "incomplete":
                    flagValue |= 4;
                    break;
                case "skip":
                    flagValue |= 8;
                    break;
                case "auto":
                    flagValue = -1;
                    break;
                }
            }

            return flagValue;
        }

        @Override
        public Integer visit(
            AstLiteralBytesValue value,
            State state)
        {
            return -1;
        }

        @Override
        public Integer visit(
            AstLiteralByteValue value,
            State state)
        {
            return -1;
        }

        @Override
        public Integer visit(
            AstLiteralShortValue value,
            State state)
        {
            return -1;
        }

        @Override
        public Integer visit(
            AstLiteralIntegerValue value,
            State state)
        {
            return value.getValue();
        }

        @Override
        public Integer visit(
            AstLiteralLongValue value,
            State state)
        {
            return -1;
        }

        @Override
        public Integer visit(
            AstLiteralURIValue value,
            State state)
        {
            return -1;
        }
    }

    private static final class GenerateAffinityOptionValueVisitor implements AstValue.Visitor<Long, State>
    {
        @Override
        public Long visit(
            AstExpressionValue<?> value,
            State state)
        {
            return ((Number) value.getValue()).longValue();
        }

        @Override
        public Long visit(
            AstLiteralTextValue value,
            State state)
        {
            throw new IllegalArgumentException("zilla:affinity expects a numeric value");
        }

        @Override
        public Long visit(
            AstLiteralBytesValue value,
            State state)
        {
            throw new IllegalArgumentException("zilla:affinity expects a numeric value");
        }

        @Override
        public Long visit(
            AstLiteralByteValue value,
            State state)
        {
            return value.getValue().longValue();
        }

        @Override
        public Long visit(
            AstLiteralShortValue value,
            State state)
        {
            return value.getValue().longValue();
        }

        @Override
        public Long visit(
            AstLiteralIntegerValue value,
            State state)
        {
            return value.getValue().longValue();
        }

        @Override
        public Long visit(
            AstLiteralLongValue value,
            State state)
        {
            return value.getValue();
        }

        @Override
        public Long visit(
            AstLiteralURIValue value,
            State state)
        {
            throw new IllegalArgumentException("zilla:affinity expects a numeric value");
        }
    }

    private static final class GenerateAckOptionValueVisitor implements AstValue.Visitor<Integer, State>
    {
        @Override
        public Integer visit(
                AstExpressionValue<?> value,
                State state)
        {
            return (int) value.getValue();
        }

        @Override
        public Integer visit(
                AstLiteralTextValue value,
                State state)
        {
            return -1;
        }

        @Override
        public Integer visit(
                AstLiteralBytesValue value,
                State state)
        {
            return -1;
        }

        @Override
        public Integer visit(
                AstLiteralByteValue value,
                State state)
        {
            return -1;
        }

        @Override
        public Integer visit(
                AstLiteralShortValue value,
                State state)
        {
            return -1;
        }

        @Override
        public Integer visit(
                AstLiteralIntegerValue value,
                State state)
        {
            return value.getValue();
        }

        @Override
        public Integer visit(
                AstLiteralLongValue value,
                State state)
        {
            return value.getValue().intValue();
        }

        @Override
        public Integer visit(
                AstLiteralURIValue value,
                State state)
        {
            return -1;
        }
    }
}
