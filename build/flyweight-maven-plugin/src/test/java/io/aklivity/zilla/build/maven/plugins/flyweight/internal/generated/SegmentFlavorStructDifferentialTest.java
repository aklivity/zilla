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
package io.aklivity.zilla.build.maven.plugins.flyweight.internal.generated;

import static java.nio.ByteBuffer.allocateDirect;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.PrimitiveIterator;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;

import org.junit.Test;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * Reads the same random bytes with both generated flavors of each struct and requires every public member to
 * answer the same value, or fail the same way. Each struct joins this list as the segment flavor learns to read it.
 */
public class SegmentFlavorStructDifferentialTest
{
    private static final String BUFFER_PACKAGE = "io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types";
    private static final String SEGMENT_PACKAGE = BUFFER_PACKAGE + ".segment";

    private static final List<String> STRUCTS = List.of(
        "fixed.FixedNativeFW",
        "fixed.FixedAfterVariableFW",
        "fixed.FixedWithOctetsFW",
        "fixedNetwork.FixedNetworkFW",
        "fixedNetwork.FixedNetworkAfterVariableFW",
        "inner.IntegersFW",
        "inner.FlatFW",
        "String8FW",
        "String16FW",
        "String16FW!network",
        "String32FW",
        "String32FW!network",
        "Varint32FW",
        "Varint64FW",
        "Varuint32FW",
        "Varuint32nFW",
        "BoundedOctets8FW",
        "BoundedOctets16FW",
        "BoundedOctets16FW!network",
        "BoundedOctets32FW",
        "BoundedOctets32FW!network",
        "VarStringFW",
        "Array8FW(String8FW)",
        "Array16FW(String8FW)",
        "Array16FW(String8FW)!network",
        "Array32FW(String8FW)",
        "Array32FW(String8FW)!network",
        "Map8FW(String8FW,String8FW)",
        "Map16FW(String8FW,String8FW)",
        "Map16FW(String8FW,String8FW)!network",
        "Map32FW(String8FW,String8FW)",
        "Map32FW(String8FW,String8FW)!network",
        "List0FW",
        "List8FW",
        "List32FW",
        "List32FW!network",
        "inner.ListWithMissingFieldByteFW",
        "inner.ListWithPhysicalAndLogicalLengthFW",
        "inner.ListWithEnumFW",
        "inner.VariantOfListFW",
        "inner.ListFromVariantOfListFW",
        "inner.ListWithTypedefFW",
        "inner.ListWithArrayFW",
        "inner.ListWithMapFW",
        "inner.ListWithConstrainedMapFW",
        "inner.ListWithEnumAndVariantWithDefaultFW",
        "listFixed.ListOfPrimitivesFW",
        "listFixedNetwork.ListOfPrimitivesNetworkFW",
        "inner.IntegerFixedArraysFW",
        "inner.IntegerVariableArraysFW",
        "inner.RollFW",
        "inner.EnumWithInt8FW",
        "inner.EnumWithInt16FW",
        "inner.EnumWithInt32FW",
        "inner.EnumWithInt64FW",
        "inner.EnumWithUint8FW",
        "inner.EnumWithUint16FW",
        "inner.EnumWithUint32FW",
        "inner.EnumWithUint64FW",
        "inner.EnumWithStringFW",
        "inner.UnionOctetsFW",
        "inner.UnionChildFW",
        "inner.UnionWithEnumFW",
        "networkOrder.UnionUnsignedFW",
        "networkOrder.UnionStringFW",
        "inner.VariantUint8KindWithString32TypeFW",
        "inner.VariantUint8KindWithInt64TypeFW",
        "inner.VariantEnumKindOfStringFW",
        "inner.VariantEnumKindOfInt8FW",
        "inner.VariantEnumKindOfInt16FW",
        "inner.VariantEnumKindWithInt32FW",
        "inner.VariantOfInt32FW",
        "inner.VariantEnumKindOfUint8FW",
        "inner.VariantEnumKindOfUint16FW",
        "inner.VariantEnumKindOfUint32FW",
        "inner.VariantUint8KindOfUint64FW");

    private static final Set<String> EXCLUDED =
        Set.of("buffer", "segment", "getClass", "hashCode", "notify", "notifyAll", "wait");

    private static final int CAPACITY = 2048;
    private static final int ROUNDS = 200;

    @Test
    public void shouldReadRandomBytesTheSameWithBothFlavors() throws Exception
    {
        int compared = 0;

        for (String struct : STRUCTS)
        {
            for (Supplier<DirectBufferEx> backing : List.<Supplier<DirectBufferEx>>of(
                () -> new UnsafeBufferEx(new byte[CAPACITY]),
                () -> new UnsafeBufferEx(allocateDirect(CAPACITY + 64), 16, CAPACITY)))
            {
                compared += compare(struct, backing);
            }
        }

        assertTrue("compared " + compared, compared > 0);
    }

    private static int compare(
        String struct,
        Supplier<DirectBufferEx> backing) throws Exception
    {
        final boolean network = struct.endsWith("!network");
        final String declared = network ? struct.substring(0, struct.indexOf('!')) : struct;
        final String item = declared.contains("(")
            ? declared.substring(declared.indexOf('(') + 1, declared.length() - 1)
            : null;
        final String name = item != null ? declared.substring(0, declared.indexOf('(')) : declared;
        final Class<?> bufferFlavor = Class.forName(BUFFER_PACKAGE + "." + name);
        final Class<?> segmentFlavor = Class.forName(SEGMENT_PACKAGE + "." + name);
        final Method bufferWrap = bufferFlavor.getMethod("wrap", DirectBufferEx.class, int.class, int.class);
        final Method segmentWrap = segmentFlavor.getMethod("wrap", DirectBufferEx.class, int.class, int.class);

        final List<Method> members = new ArrayList<>();
        for (Method method : bufferFlavor.getMethods())
        {
            if (method.getParameterCount() == 0 &&
                !Modifier.isStatic(method.getModifiers()) &&
                !EXCLUDED.contains(method.getName()))
            {
                members.add(method);
            }
        }

        final Random random = new Random(struct.hashCode());
        int compared = 0;

        for (int round = 0; round < ROUNDS; round++)
        {
            final DirectBufferEx buffer = backing.get();
            final byte[] bytes = new byte[CAPACITY];
            random.nextBytes(bytes);
            if (round % 2 == 1)
            {
                for (int index = 0; index < bytes.length; index++)
                {
                    if (random.nextInt(4) == 0)
                    {
                        bytes[index] = 0x40;
                    }
                }
            }
            ((UnsafeBufferEx) buffer).putBytes(0, bytes);

            final Object expected = instantiate(bufferFlavor, BUFFER_PACKAGE, item, network);
            final Object actual = instantiate(segmentFlavor, SEGMENT_PACKAGE, item, network);

            final String expectedWrap = outcome(() -> bufferWrap.invoke(expected, buffer, 0, CAPACITY));
            final String actualWrap = outcome(() -> segmentWrap.invoke(actual, buffer, 0, CAPACITY));
            assertEquals(struct + " wrap, round " + round, expectedWrap, actualWrap);

            if (!expectedWrap.startsWith("threw"))
            {
                for (Method member : members)
                {
                    final Method other = segmentFlavor.getMethod(member.getName());

                    assertEquals(struct + "." + member.getName() + ", round " + round,
                        outcome(() -> member.invoke(expected)),
                        outcome(() -> other.invoke(actual)));
                    compared++;
                }
            }
        }

        return compared;
    }

    private static Object instantiate(
        Class<?> type,
        String itemPackage,
        String item,
        boolean network) throws Exception
    {
        final List<Object> arguments = new ArrayList<>();

        if (item != null)
        {
            for (String itemName : item.split(","))
            {
                arguments.add(Class.forName(itemPackage + "." + itemName).getConstructor().newInstance());
            }
        }

        if (network)
        {
            arguments.add(ByteOrder.BIG_ENDIAN);
        }

        Constructor<?> constructor = null;
        for (Constructor<?> candidate : type.getConstructors())
        {
            boolean matches = candidate.getParameterCount() == arguments.size();

            for (int index = 0; matches && index < arguments.size(); index++)
            {
                matches = candidate.getParameterTypes()[index].isInstance(arguments.get(index));
            }

            if (matches)
            {
                constructor = candidate;
            }
        }

        return constructor.newInstance(arguments.toArray());
    }

    private static String describe(
        Object value) throws Exception
    {
        String description = String.valueOf(value);

        if (value != null && value.getClass().getSimpleName().equals("OctetsFW"))
        {
            final DirectBufferEx bytes = (DirectBufferEx) value.getClass().getMethod("value").invoke(value);
            final byte[] content = new byte[bytes.capacity()];
            bytes.getBytes(0, content);
            description += " " + java.util.HexFormat.of().formatHex(content);
        }
        else if (value instanceof PrimitiveIterator)
        {
            final List<Object> elements = new ArrayList<>();
            final PrimitiveIterator<?, ?> iterator = (PrimitiveIterator<?, ?>) value;
            while (iterator.hasNext())
            {
                elements.add(iterator.next());
            }
            description = "elements " + elements;
        }
        else if (value instanceof DirectBufferEx)
        {
            final DirectBufferEx bytes = (DirectBufferEx) value;
            final byte[] content = new byte[bytes.capacity()];
            bytes.getBytes(0, content);
            description = "view " + java.util.HexFormat.of().formatHex(content);
        }

        return description;
    }

    private interface Call
    {
        Object call() throws Exception;
    }

    private static String outcome(
        Call call)
    {
        String result;

        try
        {
            result = "returned " + describe(call.call());
        }
        catch (InvocationTargetException ex)
        {
            result = "threw " + ex.getCause().getClass().getName();
        }
        catch (AssertionError ex)
        {
            result = "asserted " + ex.getMessage();
        }
        catch (Exception ex)
        {
            result = "failed " + ex;
        }

        return result.replace(SEGMENT_PACKAGE, BUFFER_PACKAGE);
    }
}
