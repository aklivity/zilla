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
import static io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate.SegmentReads.bufferLocal;
import static io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate.SegmentReads.byteAt;
import static io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate.TypeNames.DIRECT_BUFFER_TYPE;
import static io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate.TypeNames.MUTABLE_DIRECT_BUFFER_TYPE;
import static io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate.TypeNames.VALUE_LAYOUT_TYPE;
import static javax.lang.model.element.Modifier.FINAL;
import static javax.lang.model.element.Modifier.PRIVATE;
import static javax.lang.model.element.Modifier.PUBLIC;
import static javax.lang.model.element.Modifier.STATIC;

import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.CodeBlock;
import com.squareup.javapoet.FieldSpec;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.ParameterizedTypeName;
import com.squareup.javapoet.TypeName;
import com.squareup.javapoet.TypeSpec;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.Accessor;

public final class Varuint32nFlyweightGenerator extends ClassSpecGenerator
{
    private final TypeSpec.Builder classBuilder;
    private final BuilderClassBuilder builderClassBuilder;
    private final Accessor accessor;

    public Varuint32nFlyweightGenerator(
        ClassName flyweightType,
        Accessor accessor)
    {
        super(flyweightType.peerClass("Varuint32nFW"));

        this.accessor = accessor;

        this.classBuilder = classBuilder(thisName).superclass(flyweightType).addModifiers(PUBLIC, FINAL);
        this.builderClassBuilder = new BuilderClassBuilder(thisName, flyweightType.nestedClass("Builder"), accessor);
    }

    @Override
    public TypeSpec generate()
    {
        return classBuilder.addField(fieldSize())
                           .addMethod(sizeofMethod())
                           .addMethod(limitMethod())
                           .addMethod(valueMethod())
                           .addMethod(tryWrapMethod())
                           .addMethod(wrapMethod())
                           .addMethod(toStringMethod())
                           .addMethod(length0Method())
                           .addMethod(unpaddedMethod())
                           .addType(builderClassBuilder.build())
                           .build();
    }

    private FieldSpec fieldSize()
    {
        return FieldSpec.builder(int.class, "size", PRIVATE)
                .build();
    }

    private MethodSpec sizeofMethod()
    {
        return methodBuilder("sizeof")
                .addModifiers(PUBLIC, STATIC)
                .returns(int.class)
                .addParameter(int.class, "nvalue")
                .beginControlFlow("if (nvalue < -1 || nvalue > 0x0FFFFFFF)")
                    .addStatement("throw new $T(String.format($S, nvalue))", IllegalArgumentException.class,
                            "Input value %d out of range")
                .endControlFlow()
                .addStatement("int value = nvalue + 1")
                .addStatement("int bits = $1T.SIZE - $1T.numberOfLeadingZeros(value)", java.lang.Integer.class)
                .addStatement("int size = Math.max(1, (bits + 6) / 7)")
                .addStatement("return size")
                .build();
    }

    private MethodSpec limitMethod()
    {
        return methodBuilder("limit")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(int.class)
                .addStatement("return offset() + size")
                .build();
    }

    private MethodSpec valueMethod()
    {
        return methodBuilder("value")
                .addModifiers(PUBLIC)
                .returns(int.class)
                .addCode(bufferLocal(accessor))
                .addStatement("final int offset = offset()")
                .addStatement("final int limit = limit()")
                .addStatement("int value = 0")
                .addStatement("int progress = offset")
                .beginControlFlow("if (progress < limit)")
                    .addStatement("int shift = 0")
                    .addStatement("int bits")
                    .beginControlFlow("do")
                        .addStatement("bits = $L", byteAt(accessor, "buffer", "progress"))
                        .addStatement("value |= (bits & 0x7F) << shift")
                        .addStatement("shift += 7")
                        .addStatement("progress++")
                    .endControlFlow("while (progress < limit && (bits & 0x80) != 0)")
                .endControlFlow()
                .addStatement("return value - 1")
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
                .beginControlFlow("if (null == super.tryWrap(buffer, offset, maxLimit) || maxLimit - offset < 1)")
                    .addStatement("return null")
                .endControlFlow()
                .addStatement("size = length0()")
                .beginControlFlow("if (size < 0 || unpadded(size) > 5 || limit() > maxLimit)")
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
                .addStatement("checkLimit(offset + 1, maxLimit)")
                .addStatement("size = length0()")
                .beginControlFlow("if (size < 0 || unpadded(size) > 5)")
                    .addStatement("throw new $T(String.format($S, offset))", IllegalArgumentException.class,
                            "varuint32 value at offset %d exceeds 32 bits")
                .endControlFlow()
                .addStatement("checkLimit(limit(), maxLimit)")
                .addStatement("return this")
                .build();
    }

    private MethodSpec toStringMethod()
    {
        return methodBuilder("toString")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(String.class)
                .addStatement("return Integer.toString(value())")
                .build();
    }

    private MethodSpec length0Method()
    {
        return methodBuilder("length0")
                .addModifiers(PRIVATE)
                .returns(int.class)
                .addCode(bufferLocal(accessor))
                .addStatement("final int offset = offset()")
                .addStatement("final int maxPos = maxLimit()")
                .addStatement("int index = 0")
                .beginControlFlow("while (index + offset < maxPos && ($L & 0x80) != 0)",
                    byteAt(accessor, "buffer", "index + offset"))
                    .addStatement("index++")
                .endControlFlow()
                .addStatement("int size = 1 + index")
                .addStatement("return size")
                .build();
    }

    private MethodSpec unpaddedMethod()
    {
        return methodBuilder("unpadded")
                .addModifiers(PRIVATE)
                .addParameter(int.class, "size")
                .returns(int.class)
                .addCode(bufferLocal(accessor))
                .addStatement("final int offset = offset()")
                .addStatement("final int maxPos = maxLimit()")
                .addStatement("int index = size - 1")
                .beginControlFlow("while (" +
                    "index + offset > offset && " +
                    "index + offset < maxPos && " +
                    "($L & 0x7f) == 0)", byteAt(accessor, "buffer", "index + offset"))
                    .addStatement("index--")
                .endControlFlow()
                .addStatement("int unpadded = 1 + index")
                .addStatement("return unpadded")
                .build();
    }

    private static final class BuilderClassBuilder
    {
        private final TypeSpec.Builder classBuilder;
        private final ClassName classType;
        private final ClassName flyweightType;
        private final Accessor accessor;

        private BuilderClassBuilder(
            ClassName flyweightType,
            ClassName builderRawType,
            Accessor accessor)
        {
            this.accessor = accessor;
            TypeName builderType = ParameterizedTypeName.get(builderRawType, flyweightType);

            this.flyweightType = flyweightType;
            this.classType = flyweightType.nestedClass("Builder");
            this.classBuilder = classBuilder(classType.simpleName())
                    .addModifiers(PUBLIC, STATIC, FINAL)
                    .superclass(builderType);
        }

        public TypeSpec build()
        {
            return classBuilder.addField(fieldValueSet())
                    .addMethod(constructor())
                    .addMethod(wrapMethod())
                    .addMethod(setMethod())
                    .addMethod(setpMethod())
                    .addMethod(buildMethod())
                    .build();
        }

        private FieldSpec fieldValueSet()
        {
            return FieldSpec.builder(boolean.class, "valueSet", PRIVATE)
                    .build();
        }

        private MethodSpec constructor()
        {
            return constructorBuilder()
                    .addModifiers(PUBLIC)
                    .addStatement("super(new $T())", flyweightType)
                    .build();
        }

        private MethodSpec wrapMethod()
        {
            return methodBuilder("wrap")
                    .addAnnotation(Override.class)
                    .addModifiers(PUBLIC)
                    .returns(flyweightType.nestedClass("Builder"))
                    .addParameter(MUTABLE_DIRECT_BUFFER_TYPE, "buffer")
                    .addParameter(int.class, "offset")
                    .addParameter(int.class, "maxLimit")
                    .addStatement("checkLimit(offset + 1, maxLimit)")
                    .addStatement("super.wrap(buffer, offset, maxLimit)")
                    .addStatement("this.valueSet = false")
                    .addStatement("return this")
                    .build();
        }

        private MethodSpec setMethod()
        {
            return methodBuilder("set")
                    .addModifiers(PUBLIC)
                    .returns(flyweightType.nestedClass("Builder"))
                    .addParameter(int.class, "nvalue")
                    .beginControlFlow("if (nvalue < -1 || nvalue > 0x0FFFFFFF)")
                        .addStatement("throw new $T(String.format($S, nvalue))", IllegalArgumentException.class,
                                "Input value %d out of range")
                    .endControlFlow()
                    .addStatement("int value = nvalue + 1")
                    .addStatement("int progress = offset()")
                    .addStatement("int width = value == 0 ? 1 : 1 + $1T.numberOfTrailingZeros($1T.highestOneBit(value))",
                            java.lang.Integer.class)
                    .addStatement("int size = width / 7")
                    .beginControlFlow("if (size * 7 < width)")
                        .addStatement("size++")
                    .endControlFlow()
                    .addStatement("int newLimit = progress + size")
                    .addStatement("checkLimit(newLimit, maxLimit())")
                    .addCode(bufferLocal())
                    .beginControlFlow("do")
                        .addStatement("int bits = value & 0x7F")
                        .addStatement("value >>= 7")
                        .beginControlFlow("if (value != 0)")
                            .addStatement("bits |= 0x80")
                        .endControlFlow()
                        .addCode(progressPut())
                    .endControlFlow("while (value > 0)")
                    .addStatement("limit(newLimit)")
                    .addStatement("valueSet = true")
                    .addStatement("return this")
                    .build();
        }

        private MethodSpec setpMethod()
        {
            return methodBuilder("set")
                    .addModifiers(PUBLIC)
                    .returns(flyweightType.nestedClass("Builder"))
                    .addParameter(int.class, "nvalue")
                    .addParameter(int.class, "padding")
                    .beginControlFlow("if (nvalue < -1 || nvalue > 0x0FFFFFFF)")
                        .addStatement("throw new $T(String.format($S, nvalue))", IllegalArgumentException.class,
                                "Input value %d out of range")
                    .endControlFlow()
                    .addStatement("int value = nvalue + 1")
                    .addStatement("int progress = offset()")
                    .addStatement("int width = value == 0 ? 1 : 1 + $1T.numberOfTrailingZeros($1T.highestOneBit(value))",
                            java.lang.Integer.class)
                    .addStatement("int size = width / 7")
                    .beginControlFlow("if (size * 7 < width)")
                        .addStatement("size++")
                    .endControlFlow()
                    .addStatement("int newLimit = progress + size + $T.max(padding, 0)", Math.class)
                    .addStatement("checkLimit(newLimit, maxLimit())")
                    .addCode(bufferLocal())
                    .beginControlFlow("do")
                        .addStatement("int bits = value & 0x7F")
                        .addStatement("value >>= 7")
                        .beginControlFlow("if (value != 0 || padding > 0)")
                            .addStatement("bits |= 0x80")
                        .endControlFlow()
                        .addCode(progressPut())
                    .endControlFlow("while (value > 0 || padding-- > 0)")
                    .addStatement("limit(newLimit)")
                    .addStatement("valueSet = true")
                    .addStatement("return this")
                    .build();
        }

        private CodeBlock progressPut()
        {
            return accessor == Accessor.SEGMENT
                ? CodeBlock.builder()
                    .addStatement("segment().set($T.JAVA_BYTE, base() + progress++, (byte) (bits & 0xFF))", VALUE_LAYOUT_TYPE)
                    .build()
                : CodeBlock.builder()
                    .addStatement("buffer.putByte(progress++, (byte) (bits & 0xFF))")
                    .build();
        }

        private CodeBlock bufferLocal()
        {
            return accessor == Accessor.SEGMENT
                ? CodeBlock.of("")
                : CodeBlock.builder().addStatement("final MutableDirectBufferEx buffer = buffer()").build();
        }

        private MethodSpec buildMethod()
        {
            return methodBuilder("build")
                    .addAnnotation(Override.class)
                    .addModifiers(PUBLIC)
                    .beginControlFlow("if (!valueSet)")
                        .addStatement("throw new $T($S)", IllegalArgumentException.class, "value not set")
                    .endControlFlow()
                    .addStatement("return super.build()")
                    .returns(flyweightType)
                    .build();
        }
    }
}
