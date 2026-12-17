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
package io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate;

import static com.squareup.javapoet.MethodSpec.constructorBuilder;
import static com.squareup.javapoet.MethodSpec.methodBuilder;
import static com.squareup.javapoet.TypeSpec.classBuilder;
import static io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate.SegmentWrites.copyFromBuffer;
import static io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate.SegmentWrites.lengthAt;
import static io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate.TypeNames.BIT_UTIL_TYPE;
import static io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate.TypeNames.DIRECT_BUFFER_TYPE;
import static io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate.TypeNames.MUTABLE_DIRECT_BUFFER_TYPE;
import static io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate.TypeNames.UNSAFE_BUFFER_EX_TYPE;
import static io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate.TypeNames.VALUE_LAYOUT_TYPE;
import static javax.lang.model.element.Modifier.FINAL;
import static javax.lang.model.element.Modifier.PRIVATE;
import static javax.lang.model.element.Modifier.PUBLIC;
import static javax.lang.model.element.Modifier.STATIC;

import java.nio.ByteOrder;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import com.squareup.javapoet.AnnotationSpec;
import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.CodeBlock;
import com.squareup.javapoet.FieldSpec;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.ParameterizedTypeName;
import com.squareup.javapoet.TypeName;
import com.squareup.javapoet.TypeSpec;
import com.squareup.javapoet.TypeVariableName;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.Accessor;

public final class Map16FWGenerator extends ParameterizedTypeSpecGenerator
{
    private final TypeSpec.Builder classBuilder;
    private final TypeVariableName typeVarK;
    private final TypeVariableName typeVarV;
    private final BuilderClassBuilder builderClassBuilder;
    private final Accessor accessor;

    public Map16FWGenerator(
        ClassName flyweightType,
        ParameterizedTypeName mapType,
        Accessor accessor)
    {
        super(ParameterizedTypeName.get(flyweightType.peerClass("Map16FW"),
                TypeVariableName.get("K", flyweightType), TypeVariableName.get("V", flyweightType)));
        this.accessor = accessor;
        this.typeVarK = (TypeVariableName) thisName.typeArguments.get(0);
        this.typeVarV = (TypeVariableName) thisName.typeArguments.get(1);
        this.classBuilder = classBuilder(thisRawName)
            .superclass(mapType)
            .addModifiers(PUBLIC, FINAL)
            .addTypeVariable(typeVarK)
            .addTypeVariable(typeVarV);

        this.builderClassBuilder = new BuilderClassBuilder(thisName, mapType, flyweightType, accessor);
    }

    @Override
    public TypeSpec generate()
    {
        if (accessor == Accessor.SEGMENT)
        {
            classBuilder
                .addField(lengthLayout("LENGTH_BIG_ENDIAN", "BIG_ENDIAN"))
                .addField(lengthLayout("LENGTH_LITTLE_ENDIAN", "LITTLE_ENDIAN"));
        }

        return classBuilder
            .addField(lengthSizeConstant())
            .addField(fieldCountSizeConstant())
            .addField(lengthOffsetConstant())
            .addField(fieldCountOffsetConstant())
            .addField(fieldsOffsetConstant())
            .addField(lengthMaxValueConstant())
            .addField(byteOrderField())
            .addField(keyField())
            .addField(valueField())
            .addField(entriesField())
            .addMethod(constructor())
            .addMethod(constructorWithByteOrder())
            .addMethod(lengthMethod())
            .addMethod(fieldCountMethod())
            .addMethod(entriesMethod())
            .addMethod(forEachMethod())
            .addMethod(tryWrapMethod())
            .addMethod(wrapMethod())
            .addMethod(limitMethod())
            .addMethod(toStringMethod())
            .addType(builderClassBuilder.build())
            .build();
    }

    private FieldSpec lengthLayout(
        String name,
        String order)
    {
        return FieldSpec.builder(ClassName.get("java.lang.foreign", "ValueLayout", "OfShort"), name, PRIVATE, STATIC, FINAL)
            .initializer("$T.JAVA_SHORT_UNALIGNED.withOrder($T.$L)", VALUE_LAYOUT_TYPE, ByteOrder.class, order)
            .build();
    }

    private FieldSpec lengthSizeConstant()
    {
        return FieldSpec.builder(int.class, "LENGTH_SIZE", PRIVATE, STATIC, FINAL)
            .initializer("$T.SIZE_OF_SHORT", BIT_UTIL_TYPE)
            .build();
    }

    private FieldSpec fieldCountSizeConstant()
    {
        return FieldSpec.builder(int.class, "FIELD_COUNT_SIZE", PRIVATE, STATIC, FINAL)
            .initializer("$T.SIZE_OF_SHORT", BIT_UTIL_TYPE)
            .build();
    }

    private FieldSpec lengthOffsetConstant()
    {
        return FieldSpec.builder(int.class, "LENGTH_OFFSET", PRIVATE, STATIC, FINAL)
            .initializer("0")
            .build();
    }

    private FieldSpec fieldCountOffsetConstant()
    {
        return FieldSpec.builder(int.class, "FIELD_COUNT_OFFSET", PRIVATE, STATIC, FINAL)
            .initializer("LENGTH_OFFSET + LENGTH_SIZE")
            .build();
    }

    private FieldSpec fieldsOffsetConstant()
    {
        return FieldSpec.builder(int.class, "FIELDS_OFFSET", PRIVATE, STATIC, FINAL)
            .initializer("FIELD_COUNT_OFFSET + FIELD_COUNT_SIZE")
            .build();
    }

    private FieldSpec lengthMaxValueConstant()
    {
        return FieldSpec.builder(int.class, "LENGTH_MAX_VALUE", PRIVATE, STATIC, FINAL)
            .initializer("0xFFFF")
            .build();
    }

    private FieldSpec byteOrderField()
    {
        return FieldSpec.builder(ByteOrder.class, "byteOrder", PRIVATE, FINAL)
            .build();
    }

    private FieldSpec keyField()
    {
        return FieldSpec.builder(typeVarK, "keyRO", PRIVATE, FINAL)
            .build();
    }

    private FieldSpec valueField()
    {
        return FieldSpec.builder(typeVarV, "valueRO", PRIVATE, FINAL)
            .build();
    }

    private FieldSpec entriesField()
    {
        return FieldSpec.builder(DIRECT_BUFFER_TYPE, "entriesRO", PRIVATE, FINAL)
            .initializer("new $T(0L, 0)", UNSAFE_BUFFER_EX_TYPE)
            .build();
    }

    private MethodSpec constructor()
    {
        return constructorBuilder()
            .addModifiers(PUBLIC)
            .addParameter(typeVarK, "keyRO")
            .addParameter(typeVarV, "valueRO")
            .addStatement("this.keyRO = keyRO")
            .addStatement("this.valueRO = valueRO")
            .addStatement("this.byteOrder = $T.nativeOrder()", ByteOrder.class)
            .build();
    }

    private MethodSpec constructorWithByteOrder()
    {
        return constructorBuilder()
            .addModifiers(PUBLIC)
            .addParameter(typeVarK, "keyRO")
            .addParameter(typeVarV, "valueRO")
            .addParameter(ByteOrder.class, "byteOrder")
            .addStatement("this.keyRO = keyRO")
            .addStatement("this.valueRO = valueRO")
            .addStatement("this.byteOrder = byteOrder")
            .build();
    }

    private MethodSpec lengthMethod()
    {
        return methodBuilder("length")
            .addAnnotation(Override.class)
            .addModifiers(PUBLIC)
            .returns(int.class)
            .addCode(lengthBody())
            .build();
    }

    private MethodSpec fieldCountMethod()
    {
        return methodBuilder("fieldCount")
            .addAnnotation(Override.class)
            .addModifiers(PUBLIC)
            .returns(int.class)
            .addCode(fieldCountBody())
            .build();
    }

    private MethodSpec entriesMethod()
    {
        return methodBuilder("entries")
            .addAnnotation(Override.class)
            .addModifiers(PUBLIC)
            .returns(DIRECT_BUFFER_TYPE)
            .addCode(entriesBody())
            .build();
    }

    private MethodSpec forEachMethod()
    {
        TypeName parameterizedBiConsumerType = ParameterizedTypeName.get(ClassName.get(BiConsumer.class), typeVarK, typeVarV);

        return methodBuilder("forEach")
            .addAnnotation(Override.class)
            .addAnnotation(AnnotationSpec.builder(SuppressWarnings.class).addMember("value", "\"unchecked\"").build())
            .addModifiers(PUBLIC)
            .addParameter(parameterizedBiConsumerType, "consumer")
            .addStatement("int offset = offset() + FIELDS_OFFSET")
            .addStatement("int fieldCount = fieldCount()")
            .beginControlFlow("for (int i = 0; i < fieldCount; i += 2)")
            .addStatement("K key = (K) keyRO.wrap(buffer(), offset, limit())")
            .addStatement("V value = (V) valueRO.wrap(buffer(), key.limit(), limit())")
            .addStatement("consumer.accept(key, value)")
            .addStatement("offset = value.limit()")
            .endControlFlow()
            .build();
    }

    private MethodSpec tryWrapMethod()
    {
        return methodBuilder("tryWrap")
            .addAnnotation(Override.class)
            .addAnnotation(AnnotationSpec.builder(SuppressWarnings.class).addMember("value", "\"unchecked\"").build())
            .addModifiers(PUBLIC)
            .addParameter(DIRECT_BUFFER_TYPE, "buffer")
            .addParameter(int.class, "offset")
            .addParameter(int.class, "maxLimit")
            .returns(thisName)
            .beginControlFlow("if (super.tryWrap(buffer, offset, maxLimit) == null)")
            .addStatement("return null")
            .endControlFlow()
            .addStatement("int entryOffset = offset + FIELDS_OFFSET")
            .addStatement("int fieldCount = fieldCount()")
            .beginControlFlow("for (int i = 0; i < fieldCount; i += 2)")
            .addStatement("K key = (K) keyRO.tryWrap(buffer, entryOffset, maxLimit)")
            .beginControlFlow("if (key == null)")
            .addStatement("return null")
            .endControlFlow()
            .addStatement("V value = (V) valueRO.tryWrap(buffer, key.limit(), maxLimit)")
            .beginControlFlow("if (value == null)")
            .addStatement("return null")
            .endControlFlow()
            .addStatement("entryOffset = value.limit()")
            .endControlFlow()
            .addCode(wrapEntries())
            .beginControlFlow("if (limit() > maxLimit)")
            .addStatement("return null")
            .endControlFlow()
            .addStatement("return this")
            .build();
    }

    private MethodSpec wrapMethod()
    {
        return methodBuilder("wrap")
            .addAnnotation(Override.class)
            .addAnnotation(AnnotationSpec.builder(SuppressWarnings.class).addMember("value", "\"unchecked\"").build())
            .addModifiers(PUBLIC)
            .addParameter(DIRECT_BUFFER_TYPE, "buffer")
            .addParameter(int.class, "offset")
            .addParameter(int.class, "maxLimit")
            .returns(thisName)
            .addStatement("super.wrap(buffer, offset, maxLimit)")
            .addStatement("int entryOffset = offset + FIELDS_OFFSET")
            .addStatement("int fieldCount = fieldCount()")
            .beginControlFlow("for (int i = 0; i < fieldCount; i += 2)")
            .addStatement("K key = (K) keyRO.wrap(buffer, entryOffset, maxLimit)")
            .addStatement("V value = (V) valueRO.wrap(buffer, key.limit(), maxLimit)")
            .addStatement("entryOffset = value.limit()")
            .endControlFlow()
            .addCode(wrapEntries())
            .addStatement("checkLimit(limit(), maxLimit)")
            .addStatement("return this")
            .build();
    }

    private MethodSpec limitMethod()
    {
        return methodBuilder("limit")
            .addAnnotation(Override.class)
            .addModifiers(PUBLIC)
            .returns(int.class)
            .addStatement("return offset() + LENGTH_SIZE + length()")
            .build();
    }

    private MethodSpec toStringMethod()
    {
        return methodBuilder("toString")
            .addAnnotation(Override.class)
            .addModifiers(PUBLIC)
            .returns(String.class)
            .addStatement("return String.format(\"map16<%d, %d>\", length(), fieldCount())")
            .build();
    }

    private CodeBlock lengthBody()
    {
        return accessor == Accessor.SEGMENT
            ? CodeBlock.builder()
                .addStatement("return segment().get(byteOrder == $T.BIG_ENDIAN ? LENGTH_BIG_ENDIAN : LENGTH_LITTLE_ENDIAN, " +
                "base() + offset() + LENGTH_OFFSET)", ByteOrder.class)
                .build()
            : CodeBlock.builder()
                .addStatement("return buffer().getShort(offset() + LENGTH_OFFSET, byteOrder)")
                .build();
    }

    private CodeBlock fieldCountBody()
    {
        return accessor == Accessor.SEGMENT
            ? CodeBlock.builder()
                .addStatement("return segment().get(byteOrder == $T.BIG_ENDIAN ? LENGTH_BIG_ENDIAN : LENGTH_LITTLE_ENDIAN, " +
                "base() + offset() + FIELD_COUNT_OFFSET)", ByteOrder.class)
                .build()
            : CodeBlock.builder()
                .addStatement("return buffer().getShort(offset() + FIELD_COUNT_OFFSET, byteOrder)")
                .build();
    }

    private CodeBlock wrapEntries()
    {
        return accessor == Accessor.SEGMENT
            ? CodeBlock.of("")
            : CodeBlock.builder()
                .addStatement("final int itemsSize = length() - FIELD_COUNT_SIZE")
                .addStatement("entriesRO.wrap(buffer, offset + FIELDS_OFFSET, itemsSize)")
                .build();
    }

    private CodeBlock entriesBody()
    {
        return accessor == Accessor.SEGMENT
            ? CodeBlock.builder()
                .addStatement("final int itemsSize = length() - FIELD_COUNT_SIZE")
                .addStatement("entriesRO.wrap(buffer(), offset() + FIELDS_OFFSET, itemsSize)")
                .addStatement("return entriesRO")
                .build()
            : CodeBlock.builder()
                .addStatement("return entriesRO")
                .build();
    }

    private static final class BuilderClassBuilder
    {
        private final ParameterizedTypeName map16Type;
        private final TypeSpec.Builder classBuilder;
        private final TypeVariableName typeVarKB;
        private final TypeVariableName typeVarK;
        private final TypeVariableName typeVarVB;
        private final TypeVariableName typeVarV;
        private final TypeName parameterizedBuilderType;
        private final Accessor accessor;

        private BuilderClassBuilder(
            ParameterizedTypeName map16Type,
            ParameterizedTypeName mapType,
            ClassName flyweightType,
            Accessor accessor)
        {
            this.accessor = accessor;
            ClassName map16BuilderType = map16Type.rawType.nestedClass("Builder");
            ClassName mapBuilderType = mapType.rawType.nestedClass("Builder");
            ClassName flyweightBuilderType = flyweightType.nestedClass("Builder");
            this.map16Type = map16Type;
            this.typeVarK = TypeVariableName.get("K", flyweightType);
            this.typeVarKB = TypeVariableName.get("KB", ParameterizedTypeName.get(flyweightBuilderType, typeVarK));
            this.typeVarV = TypeVariableName.get("V", flyweightType);
            this.typeVarVB = TypeVariableName.get("VB", ParameterizedTypeName.get(flyweightBuilderType, typeVarV));
            TypeName parameterizedMapBuilderType = ParameterizedTypeName.get(mapBuilderType, map16Type, typeVarK, typeVarV,
                typeVarKB, typeVarVB);

            this.parameterizedBuilderType = ParameterizedTypeName.get(map16BuilderType, typeVarK, typeVarV, typeVarKB, typeVarVB);

            this.classBuilder = classBuilder(map16BuilderType.simpleName())
                .addModifiers(PUBLIC, STATIC, FINAL)
                .superclass(parameterizedMapBuilderType)
                .addTypeVariable(typeVarK)
                .addTypeVariable(typeVarV)
                .addTypeVariable(typeVarKB)
                .addTypeVariable(typeVarVB);
        }

        public TypeSpec build()
        {
            return classBuilder
                .addField(byteOrderField())
                .addField(keyRWField())
                .addField(valueRWField())
                .addField(fieldCountField())
                .addMethod(constructor())
                .addMethod(constructorWithByteOrder())
                .addMethod(wrapMethod())
                .addMethod(entryMethod())
                .addMethod(entriesMethod())
                .addMethod(buildMethod())
                .build();
        }

        private FieldSpec byteOrderField()
        {
            return FieldSpec.builder(ByteOrder.class, "byteOrder", PRIVATE, FINAL).build();
        }

        private FieldSpec keyRWField()
        {
            return FieldSpec.builder(typeVarKB, "keyRW", PRIVATE, FINAL).build();
        }

        private FieldSpec valueRWField()
        {
            return FieldSpec.builder(typeVarVB, "valueRW", PRIVATE, FINAL).build();
        }

        private FieldSpec fieldCountField()
        {
            return FieldSpec.builder(int.class, "fieldCount", PRIVATE).build();
        }

        private MethodSpec constructor()
        {
            return constructorBuilder()
                .addModifiers(PUBLIC)
                .addParameter(typeVarK, "keyRO")
                .addParameter(typeVarV, "valueRO")
                .addParameter(typeVarKB, "keyRW")
                .addParameter(typeVarVB, "valueRW")
                .addStatement("super(new Map16FW<>(keyRO, valueRO))")
                .addStatement("this.keyRW = keyRW")
                .addStatement("this.valueRW = valueRW")
                .addStatement("this.byteOrder = $T.nativeOrder()", ByteOrder.class)
                .build();
        }

        private MethodSpec constructorWithByteOrder()
        {
            return constructorBuilder()
                .addModifiers(PUBLIC)
                .addParameter(typeVarK, "keyRO")
                .addParameter(typeVarV, "valueRO")
                .addParameter(typeVarKB, "keyRW")
                .addParameter(typeVarVB, "valueRW")
                .addParameter(ByteOrder.class, "byteOrder")
                .addStatement("super(new Map16FW<>(keyRO, valueRO, byteOrder))")
                .addStatement("this.keyRW = keyRW")
                .addStatement("this.valueRW = valueRW")
                .addStatement("this.byteOrder = byteOrder")
                .build();
        }

        private MethodSpec wrapMethod()
        {
            return methodBuilder("wrap")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(parameterizedBuilderType)
                .addParameter(MUTABLE_DIRECT_BUFFER_TYPE, "buffer")
                .addParameter(int.class, "offset")
                .addParameter(int.class, "maxLimit")
                .addStatement("super.wrap(buffer, offset, maxLimit)")
                .addStatement("int newLimit = offset + FIELDS_OFFSET")
                .addStatement("checkLimit(newLimit, maxLimit)")
                .addStatement("limit(newLimit)")
                .addStatement("fieldCount = 0")
                .addStatement("return this")
                .build();
        }

        private MethodSpec entryMethod()
        {
            TypeName parameterizedConsumerTypeKey = ParameterizedTypeName.get(ClassName.get(Consumer.class), typeVarKB);
            TypeName parameterizedConsumerTypeValue = ParameterizedTypeName.get(ClassName.get(Consumer.class), typeVarVB);
            return methodBuilder("entry")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(parameterizedBuilderType)
                .addParameter(parameterizedConsumerTypeKey, "key")
                .addParameter(parameterizedConsumerTypeValue, "value")
                .addStatement("keyRW.wrap(buffer(), limit(), maxLimit())")
                .addStatement("key.accept(keyRW)")
                .addStatement("checkLimit(keyRW.limit(), maxLimit())")
                .addStatement("limit(keyRW.limit())")
                .addStatement("fieldCount++")
                .addStatement("valueRW.wrap(buffer(), limit(), maxLimit())")
                .addStatement("value.accept(valueRW)")
                .addStatement("checkLimit(valueRW.limit(), maxLimit())")
                .addStatement("limit(valueRW.limit())")
                .addStatement("fieldCount++")
                .addStatement("return this")
                .build();
        }

        private MethodSpec entriesMethod()
        {
            return methodBuilder("entries")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(parameterizedBuilderType)
                .addParameter(DIRECT_BUFFER_TYPE, "buffer")
                .addParameter(int.class, "srcOffset")
                .addParameter(int.class, "length")
                .addParameter(int.class, "fieldCount")
                .addCode(entriesCopy())
                .addStatement("limit(newLimit)")
                .addStatement("this.fieldCount = fieldCount")
                .addStatement("return this")
                .build();
        }

        private CodeBlock entriesCopy()
        {
            final CodeBlock copy = copyFromBuffer(accessor, "offset() + FIELDS_OFFSET", "buffer", "srcOffset", "length");

            return accessor == Accessor.SEGMENT
                ? CodeBlock.builder()
                    .addStatement("int newLimit = offset() + FIELDS_OFFSET + length")
                    .addStatement("checkLimit(newLimit, maxLimit())")
                    .addStatement("$L", copy)
                    .build()
                : CodeBlock.builder()
                    .addStatement("$L", copy)
                    .addStatement("int newLimit = offset() + FIELDS_OFFSET + length")
                    .addStatement("checkLimit(newLimit, maxLimit())")
                    .build();
        }

        private MethodSpec buildMethod()
        {
            return methodBuilder("build")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(map16Type)
                .addStatement("int length = limit() - offset() - FIELD_COUNT_OFFSET")
                .addStatement("assert length <= LENGTH_MAX_VALUE : \"Length is too large\"")
                .addStatement("assert fieldCount <= LENGTH_MAX_VALUE : \"Field count is too large\"")
                .addStatement("$L", lengthAt(accessor, "putShort", "offset() + LENGTH_OFFSET", "(short) length"))
                .addStatement("$L", lengthAt(accessor, "putShort", "offset() + FIELD_COUNT_OFFSET", "(short) fieldCount"))
                .addStatement("return super.build()")
                .build();
        }
    }
}
