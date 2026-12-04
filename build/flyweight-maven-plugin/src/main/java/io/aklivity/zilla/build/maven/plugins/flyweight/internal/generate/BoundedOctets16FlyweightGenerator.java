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
import static io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate.SegmentWrites.copyWholeArray;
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

import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.CodeBlock;
import com.squareup.javapoet.FieldSpec;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.ParameterizedTypeName;
import com.squareup.javapoet.TypeSpec;
import com.squareup.javapoet.TypeVariableName;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.Accessor;

public final class BoundedOctets16FlyweightGenerator extends ClassSpecGenerator
{
    private final TypeSpec.Builder classBuilder;
    private final ClassName visitorClass;
    private final BuilderClassBuilder builderClassBuilder;
    private final Accessor accessor;

    public BoundedOctets16FlyweightGenerator(
        ClassName flyweightType,
        ClassName boundedOctetsType,
        Accessor accessor)
    {
        super(flyweightType.peerClass("BoundedOctets16FW"));
        this.accessor = accessor;
        this.visitorClass = flyweightType.nestedClass("Visitor");
        this.classBuilder = classBuilder(thisName)
            .superclass(boundedOctetsType)
            .addModifiers(PUBLIC, FINAL);

        this.builderClassBuilder = new BuilderClassBuilder(thisName, boundedOctetsType, accessor);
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
            .addField(lengthOffsetConstant())
            .addField(valueOffsetConstant())
            .addField(valueField())
            .addField(byteOrderField())
            .addMethod(constructor())
            .addMethod(constructorWithByteOrder())
            .addMethod(getMethod())
            .addMethod(valueMethod())
            .addMethod(lengthMethod())
            .addMethod(tryWrapMethod())
            .addMethod(wrapMethod())
            .addMethod(limitMethod())
            .addMethod(toStringMethod())
            .addType(builderClassBuilder.build())
            .build();
    }


    private FieldSpec lengthSizeConstant()
    {
        return FieldSpec.builder(int.class, "LENGTH_SIZE", PRIVATE, STATIC, FINAL)
            .initializer("$T.SIZE_OF_SHORT", BIT_UTIL_TYPE)
            .build();
    }

    private FieldSpec lengthOffsetConstant()
    {
        return FieldSpec.builder(int.class, "LENGTH_OFFSET", PRIVATE, STATIC, FINAL)
            .initializer("0")
            .build();
    }

    private FieldSpec valueOffsetConstant()
    {
        return FieldSpec.builder(int.class, "VALUE_OFFSET", PRIVATE, STATIC, FINAL)
            .initializer("LENGTH_OFFSET + LENGTH_SIZE")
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

    private FieldSpec valueField()
    {
        return FieldSpec.builder(DIRECT_BUFFER_TYPE, "valueRO", PRIVATE, FINAL)
            .initializer("new $T(0L, 0)", UNSAFE_BUFFER_EX_TYPE)
            .build();
    }

    private FieldSpec byteOrderField()
    {
        return FieldSpec.builder(ByteOrder.class, "byteOrder", PRIVATE, FINAL)
            .build();
    }

    private MethodSpec constructor()
    {
        return constructorBuilder()
            .addModifiers(PUBLIC)
            .addStatement("this.byteOrder = $T.nativeOrder()", ByteOrder.class)
            .build();
    }

    private MethodSpec constructorWithByteOrder()
    {
        return constructorBuilder()
            .addModifiers(PUBLIC)
            .addParameter(ByteOrder.class, "byteOrder")
            .addStatement("this.byteOrder = byteOrder")
            .build();
    }

    private MethodSpec getMethod()
    {
        TypeVariableName typeVarT = TypeVariableName.get("T");
        return methodBuilder("get")
            .addAnnotation(Override.class)
            .addModifiers(PUBLIC)
            .addTypeVariable(typeVarT)
            .returns(typeVarT)
            .addParameter(ParameterizedTypeName.get(visitorClass, typeVarT), "visitor")
            .addStatement("return visitor.visit(buffer(), offset() + VALUE_OFFSET, limit())")
            .build();
    }

    private MethodSpec valueMethod()
    {
        return methodBuilder("value")
            .addAnnotation(Override.class)
            .addModifiers(PUBLIC)
            .returns(DIRECT_BUFFER_TYPE)
            .addCode(valueBody())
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

    private CodeBlock lengthBody()
    {
        return accessor == Accessor.SEGMENT
            ? CodeBlock.builder()
                .addStatement("return segment().get(byteOrder == $T.BIG_ENDIAN ? LENGTH_BIG_ENDIAN : LENGTH_LITTLE_ENDIAN, " +
                "base() + offset() + LENGTH_OFFSET) & 0xFFFF", ByteOrder.class)
                .build()
            : CodeBlock.builder()
                .addStatement("return buffer().getShort(offset() + LENGTH_OFFSET, byteOrder) & 0xFFFF")
                .build();
    }

    private CodeBlock wrapValue()
    {
        return accessor == Accessor.SEGMENT
            ? CodeBlock.of("")
            : CodeBlock.builder()
                .addStatement("valueRO.wrap(buffer, offset + VALUE_OFFSET, length())")
                .build();
    }

    private CodeBlock valueBody()
    {
        return accessor == Accessor.SEGMENT
            ? CodeBlock.builder()
                .addStatement("valueRO.wrap(buffer(), offset() + VALUE_OFFSET, length())")
                .addStatement("return valueRO")
                .build()
            : CodeBlock.builder()
                .addStatement("return valueRO")
                .build();
    }

    private MethodSpec tryWrapMethod()
    {
        return methodBuilder("tryWrap")
            .addAnnotation(Override.class)
            .addModifiers(PUBLIC)
            .addParameter(DIRECT_BUFFER_TYPE, "buffer")
            .addParameter(int.class, "offset")
            .addParameter(int.class, "maxLimit")
            .returns(thisName)
            .beginControlFlow("if (super.tryWrap(buffer, offset, maxLimit) == null)")
            .addStatement("return null")
            .endControlFlow()
            .addCode(wrapValue())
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
            .addModifiers(PUBLIC)
            .addParameter(DIRECT_BUFFER_TYPE, "buffer")
            .addParameter(int.class, "offset")
            .addParameter(int.class, "maxLimit")
            .returns(thisName)
            .addStatement("super.wrap(buffer, offset, maxLimit)")
            .addCode(wrapValue())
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
            .addStatement("return String.format(\"boundedOctets16[%d]\", length())")
            .build();
    }

    private static final class BuilderClassBuilder
    {
        private final TypeSpec.Builder classBuilder;
        private final ClassName boundedOctets16BuilderType;
        private final ClassName boundedOctetsType;
        private final Accessor accessor;

        private BuilderClassBuilder(
            ClassName boundedOctets16Type,
            ClassName boundedOctetsType,
            Accessor accessor)
        {
            this.accessor = accessor;
            this.boundedOctets16BuilderType = boundedOctets16Type.nestedClass("Builder");
            this.boundedOctetsType = boundedOctetsType;
            ClassName boundedOctetsBuilderType = boundedOctetsType.nestedClass("Builder");
            this.classBuilder = classBuilder(boundedOctets16BuilderType.simpleName())
                .addModifiers(PUBLIC, STATIC, FINAL)
                .superclass(ParameterizedTypeName.get(boundedOctetsBuilderType, boundedOctets16Type));
        }

        public TypeSpec build()
        {
            return classBuilder
                .addField(byteOrderField())
                .addMethod(constructor())
                .addMethod(constructorWithByteOrder())
                .addMethod(setWithFlyweight())
                .addMethod(setWithBuffer())
                .addMethod(setWithByteArray())
                .addMethod(wrapMethod())
                .build();
        }

        private FieldSpec byteOrderField()
        {
            return FieldSpec.builder(ByteOrder.class, "byteOrder", PRIVATE, FINAL).build();
        }

        private MethodSpec constructor()
        {
            return constructorBuilder()
                .addModifiers(PUBLIC)
                .addStatement("super(new BoundedOctets16FW())")
                .addStatement("this.byteOrder = $T.nativeOrder()", ByteOrder.class)
                .build();
        }

        private MethodSpec constructorWithByteOrder()
        {
            return constructorBuilder()
                .addModifiers(PUBLIC)
                .addParameter(ByteOrder.class, "byteOrder")
                .addStatement("super(new BoundedOctets16FW(byteOrder))")
                .addStatement("this.byteOrder = byteOrder")
                .build();
        }

        private CodeBlock lengthPut(
            String value)
        {
            return accessor == Accessor.SEGMENT
                ? CodeBlock.of("segment().set(byteOrder == $T.BIG_ENDIAN ? LENGTH_BIG_ENDIAN : LENGTH_LITTLE_ENDIAN, " +
                    "base() + offset() + LENGTH_OFFSET, $L)", ByteOrder.class, value)
                : CodeBlock.of("buffer().putShort(offset() + LENGTH_OFFSET, $L, byteOrder)", value);
        }

        private MethodSpec setWithFlyweight()
        {
            return methodBuilder("set")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(boundedOctets16BuilderType)
                .addParameter(boundedOctetsType, "value")
                .addStatement("int newLimit = offset() + LENGTH_SIZE + value.length()")
                .addStatement("checkLimit(newLimit, maxLimit())")
                .addStatement("$L", lengthPut("(short) (value.length() & 0xFFFF)"))
                .addStatement("$L", copyFromBuffer(accessor, "offset() + VALUE_OFFSET", "value.buffer()",
                    "value.offset() + VALUE_OFFSET", "value.length()"))
                .addStatement("limit(newLimit)")
                .addStatement("return this")
                .build();
        }

        private MethodSpec setWithBuffer()
        {
            return methodBuilder("set")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(boundedOctets16BuilderType)
                .addParameter(DIRECT_BUFFER_TYPE, "value")
                .addParameter(int.class, "offset")
                .addParameter(int.class, "length")
                .addStatement("int newLimit = offset() + LENGTH_SIZE + length")
                .addStatement("checkLimit(newLimit, maxLimit())")
                .addStatement("$L", lengthPut("(short) (length & 0xFFFF)"))
                .addStatement("$L", copyFromBuffer(accessor, "offset() + VALUE_OFFSET", "value", "offset", "length"))
                .addStatement("limit(newLimit)")
                .addStatement("return this")
                .build();
        }

        private MethodSpec setWithByteArray()
        {
            return methodBuilder("set")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(boundedOctets16BuilderType)
                .addParameter(byte[].class, "value")
                .addStatement("int newLimit = offset() + LENGTH_SIZE + value.length")
                .addStatement("checkLimit(newLimit, maxLimit())")
                .addStatement("$L", lengthPut("(short) (value.length & 0xFFFF)"))
                .addStatement("$L", copyWholeArray(accessor, "offset() + VALUE_OFFSET", "value"))
                .addStatement("limit(newLimit)")
                .addStatement("return this")
                .build();
        }

        private MethodSpec wrapMethod()
        {
            return methodBuilder("wrap")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(boundedOctets16BuilderType)
                .addParameter(MUTABLE_DIRECT_BUFFER_TYPE, "buffer")
                .addParameter(int.class, "offset")
                .addParameter(int.class, "maxLimit")
                .addStatement("checkLimit(offset + LENGTH_SIZE, maxLimit)")
                .addStatement("super.wrap(buffer, offset, maxLimit)")
                .addStatement("return this")
                .build();
        }
    }
}
