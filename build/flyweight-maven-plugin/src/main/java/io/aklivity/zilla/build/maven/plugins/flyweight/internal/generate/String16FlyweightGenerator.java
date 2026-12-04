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
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.CodeBlock;
import com.squareup.javapoet.FieldSpec;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.ParameterizedTypeName;
import com.squareup.javapoet.TypeName;
import com.squareup.javapoet.TypeSpec;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.Accessor;

public final class String16FlyweightGenerator extends ClassSpecGenerator
{
    private final TypeSpec.Builder classBuilder;
    private final BuilderClassBuilder builderClassBuilder;
    private final Accessor accessor;

    public String16FlyweightGenerator(
        ClassName stringType,
        Accessor accessor)
    {
        super(stringType.peerClass("String16FW"));

        this.accessor = accessor;

        this.classBuilder = classBuilder(thisName).superclass(stringType).addModifiers(PUBLIC, FINAL);
        this.builderClassBuilder = new BuilderClassBuilder(stringType, thisName, stringType.nestedClass("Builder"), accessor);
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
                .addField(fieldSizeLengthConstant())
                .addField(fieldByteOrder())
                .addField(valueField())
                .addMethod(constructor())
                .addMethod(constructorString())
                .addMethod(constructorStringAndByteOrder())
                .addMethod(constructorStringAndCharset())
                .addMethod(constructorStringAndCharsetAndByteOrder())
                .addMethod(constructorByteOrder())
                .addMethod(fieldSizeLengthMethod())
                .addMethod(limitMethod())
                .addMethod(valueMethod())
                .addMethod(asStringMethod())
                .addMethod(tryWrapMethod())
                .addMethod(wrapMethod())
                .addMethod(toStringMethod())
                .addMethod(lengthMethod())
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

    private FieldSpec fieldSizeLengthConstant()
    {
        return FieldSpec.builder(int.class, "FIELD_SIZE_LENGTH", PRIVATE, STATIC, FINAL)
                        .initializer("$T.SIZE_OF_SHORT", BIT_UTIL_TYPE)
                        .build();
    }

    private FieldSpec fieldByteOrder()
    {
        return FieldSpec.builder(ByteOrder.class, "byteOrder", PRIVATE, FINAL)
                        .build();
    }

    private FieldSpec valueField()
    {
        return FieldSpec.builder(DIRECT_BUFFER_TYPE, "valueRO", PRIVATE, FINAL)
                        .initializer("new $T(0L, 0)", UNSAFE_BUFFER_EX_TYPE)
                        .build();
    }

    private MethodSpec constructor()
    {
        return constructorBuilder()
                .addModifiers(PUBLIC)
                .addStatement("this.byteOrder = $T.nativeOrder()", ByteOrder.class)
                .build();
    }

    private MethodSpec constructorString()
    {
        return MethodSpec.constructorBuilder()
                         .addModifiers(PUBLIC)
                         .addParameter(String.class, "value")
                         .addStatement("this(value, $T.UTF_8)", StandardCharsets.class)
                         .build();
    }

    private MethodSpec constructorStringAndByteOrder()
    {
        return MethodSpec.constructorBuilder()
                         .addModifiers(PUBLIC)
                         .addParameter(String.class, "value")
                         .addParameter(ByteOrder.class, "byteOrder")
                         .addStatement("this(value, $T.UTF_8, byteOrder)", StandardCharsets.class)
                         .build();
    }

    private MethodSpec constructorStringAndCharset()
    {
        return MethodSpec.constructorBuilder()
                         .addModifiers(PUBLIC)
                         .addParameter(String.class, "value")
                         .addParameter(Charset.class, "charset")
                         .addStatement("this(value, $T.UTF_8, $T.nativeOrder())", StandardCharsets.class, ByteOrder.class)
                         .build();
    }

    private MethodSpec constructorStringAndCharsetAndByteOrder()
    {
        return MethodSpec.constructorBuilder()
                         .addModifiers(PUBLIC)
                         .addParameter(String.class, "value")
                         .addParameter(Charset.class, "charset")
                         .addParameter(ByteOrder.class, "byteOrder")
                         .addStatement("this.byteOrder = byteOrder")
                         .beginControlFlow("if (value != null)")
                         .addStatement("final byte[] encoded = value.getBytes(charset)")
                         .addStatement("final $T buffer = " +
                                 "new $T(new byte[FIELD_SIZE_LENGTH + Math.max(encoded.length, 1)])",
                             MUTABLE_DIRECT_BUFFER_TYPE, UNSAFE_BUFFER_EX_TYPE)
                         .addStatement("buffer.putShort(0, (short)(encoded.length & 0xFFFF), byteOrder)")
                         .addStatement("buffer.putBytes(FIELD_SIZE_LENGTH, encoded)")
                         .addStatement("wrap(buffer, 0, buffer.capacity())")
                         .nextControlFlow("else")
                         .addStatement("final $T buffer = new $T(new byte[FIELD_SIZE_LENGTH + 1])",
                                 MUTABLE_DIRECT_BUFFER_TYPE, UNSAFE_BUFFER_EX_TYPE)
                         .addStatement("buffer.putShort(0, (short) -1)")
                         .addStatement("wrap(buffer, 0, buffer.capacity())")
                         .endControlFlow()
                         .build();
    }

    private MethodSpec constructorByteOrder()
    {
        return constructorBuilder()
                .addModifiers(PUBLIC)
                .addParameter(ByteOrder.class, "byteOrder")
                .addStatement("this.byteOrder = byteOrder")
                .build();
    }

    private MethodSpec fieldSizeLengthMethod()
    {
        return methodBuilder("fieldSizeLength")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(int.class)
                .addStatement("return FIELD_SIZE_LENGTH")
                .build();
    }

    private MethodSpec limitMethod()
    {
        return methodBuilder("limit")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(int.class)
                .addStatement("return offset() + FIELD_SIZE_LENGTH + Math.max(length(), 0)")
                .build();
    }

    private MethodSpec asStringMethod()
    {
        return methodBuilder("asString")
                .addModifiers(PUBLIC)
                .addAnnotation(Override.class)
                .returns(String.class)
                .beginControlFlow("if (maxLimit() == offset() || length() == -1)")
                .addStatement("return null")
                .endControlFlow()
                .addStatement("return buffer().getStringWithoutLengthUtf8(offset() + FIELD_SIZE_LENGTH, length())")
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
                .beginControlFlow("if (null == super.tryWrap(buffer, offset, maxLimit) || " +
                                  "offset + FIELD_SIZE_LENGTH > maxLimit() || " +
                                  "limit() > maxLimit)")
                .addStatement("return null")
                .endControlFlow()
                .addCode(wrapValue())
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
                .addStatement("checkLimit(offset + FIELD_SIZE_LENGTH, maxLimit)")
                .addStatement("checkLimit(limit(), maxLimit)")
                .addCode(wrapValue())
                .addStatement("return this")
                .build();
    }

    private CodeBlock wrapValue()
    {
        return accessor == Accessor.SEGMENT
            ? CodeBlock.of("")
            : CodeBlock.builder()
                .addStatement("int length = length()")
                .beginControlFlow("if (length != -1)")
                .addStatement("valueRO.wrap(buffer, offset + FIELD_SIZE_LENGTH, length)")
                .endControlFlow()
                .build();
    }

    private MethodSpec valueMethod()
    {
        return methodBuilder("value")
                .addModifiers(PUBLIC)
                .returns(DIRECT_BUFFER_TYPE)
                .addCode(valueBody())
                .build();
    }

    private CodeBlock valueBody()
    {
        return accessor == Accessor.SEGMENT
            ? CodeBlock.builder()
                .addStatement("final int length = length()")
                .beginControlFlow("if (length != -1)")
                .addStatement("valueRO.wrap(buffer(), offset() + FIELD_SIZE_LENGTH, length)")
                .endControlFlow()
                .addStatement("return length == -1 ? null : valueRO")
                .build()
            : CodeBlock.builder()
                .addStatement("return length() == -1 ? null : valueRO")
                .build();
    }

    private MethodSpec toStringMethod()
    {
        return methodBuilder("toString")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(String.class)
                .addStatement("return maxLimit() == offset() ? \"null\" : String.format(\"\\\"%s\\\"\", asString())")
                .build();
    }

    private MethodSpec lengthMethod()
    {
        return methodBuilder("length")
                .addModifiers(PUBLIC)
                .returns(int.class)
                .addCode(lengthBody())
                .build();
    }

    private CodeBlock lengthBody()
    {
        return accessor == Accessor.SEGMENT
            ? CodeBlock.builder()
                .addStatement("int length = segment().get(byteOrder == $T.BIG_ENDIAN ? LENGTH_BIG_ENDIAN : " +
                        "LENGTH_LITTLE_ENDIAN, base() + offset()) & 0xFFFF", ByteOrder.class)
                .addStatement("return length == 65535 ? -1 : length")
                .build()
            : CodeBlock.builder()
                .addStatement("int length = buffer().getShort(offset(), byteOrder) & 0xFFFF")
                .addStatement("return length == 65535 ? -1 : length")
                .build();
    }

    private static final class BuilderClassBuilder
    {
        private final TypeSpec.Builder classBuilder;
        private final ClassName classType;
        private final ClassName stringType;
        private final ClassName string16Type;
        private final Accessor accessor;

        private BuilderClassBuilder(
            ClassName stringType,
            ClassName string16Type,
            ClassName builderRawType,
            Accessor accessor)
        {
            this.accessor = accessor;
            TypeName builderType = ParameterizedTypeName.get(builderRawType, string16Type);

            this.stringType = stringType;
            this.string16Type = string16Type;
            this.classType = string16Type.nestedClass("Builder");
            this.classBuilder = classBuilder(classType.simpleName())
                    .addModifiers(PUBLIC, STATIC, FINAL)
                    .superclass(builderType);
        }

        public TypeSpec build()
        {
            return classBuilder
                    .addField(fieldByteOrder())
                    .addField(valueSetField())
                    .addMethod(constructor())
                    .addMethod(constructorByteOrder())
                    .addMethod(wrapMethod())
                    .addMethod(setMethod())
                    .addMethod(setDirectBufferMethod())
                    .addMethod(setStringMethod())
                    .addMethod(checkLengthMethod())
                    .addMethod(buildMethod())
                    .build();
        }

        private FieldSpec fieldByteOrder()
        {
            return FieldSpec.builder(ByteOrder.class, "byteOrder", PRIVATE, FINAL)
                    .build();
        }

        private FieldSpec valueSetField()
        {
            return FieldSpec.builder(boolean.class, "valueSet", PRIVATE)
                .build();
        }

        private MethodSpec constructor()
        {
            return constructorBuilder()
                    .addModifiers(PUBLIC)
                    .addStatement("super(new $T())", string16Type)
                    .addStatement("this.byteOrder = $T.nativeOrder()", ByteOrder.class)
                    .build();
        }

        private MethodSpec constructorByteOrder()
        {
            return constructorBuilder()
                    .addModifiers(PUBLIC)
                    .addParameter(ByteOrder.class, "byteOrder")
                    .addStatement("super(new $T(byteOrder))", string16Type)
                    .addStatement("this.byteOrder = byteOrder")
                    .build();
        }


        private MethodSpec wrapMethod()
        {
            return methodBuilder("wrap")
                    .addAnnotation(Override.class)
                    .addModifiers(PUBLIC)
                    .returns(classType)
                    .addParameter(MUTABLE_DIRECT_BUFFER_TYPE, "buffer")
                    .addParameter(int.class, "offset")
                    .addParameter(int.class, "maxLimit")
                    .addStatement("checkLimit(offset + FIELD_SIZE_LENGTH, maxLimit)")
                    .addStatement("super.wrap(buffer, offset, maxLimit)")
                    .addStatement("this.valueSet = false")
                    .addStatement("return this")
                    .build();
        }

        private MethodSpec setMethod()
        {
            return methodBuilder("set")
                    .addAnnotation(Override.class)
                    .addModifiers(PUBLIC)
                    .returns(classType)
                    .addParameter(stringType, "value")
                    .beginControlFlow("if (value.length() == -1)")
                    .addStatement("int newLimit = offset() + FIELD_SIZE_LENGTH")
                    .addStatement("checkLimit(newLimit, maxLimit())")
                    .addStatement("$L", lengthAt(accessor, "putShort", "offset()", "(short) -1"))
                    .addStatement("limit(newLimit)")
                    .nextControlFlow("else")
                    .addStatement("int newLimit = offset() + FIELD_SIZE_LENGTH + value.length()")
                    .addStatement("checkLimit(newLimit, maxLimit())")
                    .addStatement("$L", lengthAt(accessor, "putShort", "offset()", "(short) value.length()"))
                    .addStatement("$L", copyFromBuffer(accessor, "offset() + 2", "value.buffer()",
                        "value.offset() + value.fieldSizeLength()", "value.length()"))
                    .addStatement("limit(newLimit)")
                    .endControlFlow()
                    .addStatement("valueSet = true")
                    .addStatement("return this")
                    .build();
        }

        private MethodSpec setDirectBufferMethod()
        {
            return methodBuilder("set")
                    .addAnnotation(Override.class)
                    .addModifiers(PUBLIC)
                    .returns(classType)
                    .addParameter(DIRECT_BUFFER_TYPE, "srcBuffer")
                    .addParameter(int.class, "srcOffset")
                    .addParameter(int.class, "length")
                    .addStatement("checkLength(length)")
                    .addStatement("int offset = offset()")
                    .addStatement("int newLimit = offset + length + FIELD_SIZE_LENGTH")
                    .addStatement("checkLimit(newLimit, maxLimit())")
                    .addStatement("$L", lengthAt(accessor, "putShort", "offset", "(short) length"))
                    .addStatement("$L", copyFromBuffer(accessor, "offset + 2", "srcBuffer", "srcOffset", "length"))
                    .addStatement("limit(newLimit)")
                    .addStatement("valueSet = true")
                    .addStatement("return this")
                    .build();
        }

        private MethodSpec setStringMethod()
        {
            return methodBuilder("set")
                    .addAnnotation(Override.class)
                    .addModifiers(PUBLIC)
                    .returns(classType)
                    .addParameter(String.class, "value")
                    .addParameter(Charset.class, "charset")
                    .beginControlFlow("if (value == null)")
                    .addStatement("int newLimit = offset() + FIELD_SIZE_LENGTH")
                    .addStatement("checkLimit(newLimit, maxLimit())")
                    .addStatement("$L", lengthAt(accessor, "putShort", "offset()", "(short) -1"))
                    .addStatement("limit(newLimit)")
                    .nextControlFlow("else")
                    .addStatement("byte[] charBytes = value.getBytes(charset)")
                    .addStatement("checkLength(charBytes.length)")
                    .addStatement("int newLimit = offset() + FIELD_SIZE_LENGTH + charBytes.length")
                    .addStatement("checkLimit(newLimit, maxLimit())")
                    .addStatement("$L", lengthAt(accessor, "putShort", "offset()", "(short) charBytes.length"))
                    .addStatement("$L", copyWholeArray(accessor, "offset() + 2", "charBytes"))
                    .addStatement("limit(newLimit)")
                    .endControlFlow()
                    .addStatement("valueSet = true")
                    .addStatement("return this")
                    .build();
        }

        private MethodSpec checkLengthMethod()
        {
            return methodBuilder("checkLength")
                    .addModifiers(PRIVATE, STATIC)
                    .addParameter(int.class, "length")
                    .addStatement("final int maxLength = 65534")
                    .beginControlFlow("if (length > maxLength)")
                    .addStatement(
                            "final String msg = String.format(\"length=%d is beyond maximum length=%d\", length, maxLength)")
                    .addStatement("throw new IllegalArgumentException(msg)")
                    .endControlFlow()
                    .build();
        }

        private MethodSpec buildMethod()
        {
            return methodBuilder("build")
                    .addAnnotation(Override.class)
                    .returns(string16Type)
                    .addModifiers(PUBLIC)
                    .beginControlFlow("if (!valueSet)")
                    .addStatement("set(null, $T.UTF_8)", StandardCharsets.class)
                    .endControlFlow()
                    .addStatement("return super.build()")
                    .build();
        }
    }
}
