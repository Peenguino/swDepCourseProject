/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.apache.commons.imaging.common;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.ByteOrder;

import org.junit.jupiter.api.Test;

/**
 * Lab 4 (mutation testing): serializzazione byte per byte in entrambe le endianness.
 * <p>
 * I test esistenti verificano soprattutto il round-trip {@code toX(toBytes(v)) == v}: se lo stesso errore di shift o di offset e'
 * presente in scrittura e lettura, il round-trip lo maschera. Qui il valore atteso e' scritto a mano (rappresentazione IEEE 754 /
 * complemento a due nota) e si usano array di 2 elementi, cosi' il secondo elemento e' scritto a offset diverso da zero.
 * </p>
 */
class ByteConversionsMutationTest {

    private static final ByteOrder BE = ByteOrder.BIG_ENDIAN;
    private static final ByteOrder LE = ByteOrder.LITTLE_ENDIAN;

    private static byte[] b(final int... values) {
        final byte[] r = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            r[i] = (byte) values[i];
        }
        return r;
    }

    @Test
    void testShorts() {
        final short[] v = { (short) 0x81F2, 0x0304 };
        assertArrayEquals(b(0x81, 0xF2, 0x03, 0x04), ByteConversions.toBytes(v, BE));
        assertArrayEquals(b(0xF2, 0x81, 0x04, 0x03), ByteConversions.toBytes(v, LE));
        assertArrayEquals(v, ByteConversions.toShorts(b(0x81, 0xF2, 0x03, 0x04), BE));
        assertArrayEquals(v, ByteConversions.toShorts(b(0xF2, 0x81, 0x04, 0x03), LE));
        assertEquals(0xF281, ByteConversions.toUInt16(b(0x81, 0xF2), LE));
        assertEquals(0x0304, ByteConversions.toUInt16(b(0x00, 0x03, 0x04), 1, BE));
    }

    @Test
    void testInts() {
        final int[] v = { 0x81F20304, 0x05060708 };
        assertArrayEquals(b(0x81, 0xF2, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08), ByteConversions.toBytes(v, BE));
        assertArrayEquals(b(0x04, 0x03, 0xF2, 0x81, 0x08, 0x07, 0x06, 0x05), ByteConversions.toBytes(v, LE));
        assertArrayEquals(v, ByteConversions.toInts(b(0x04, 0x03, 0xF2, 0x81, 0x08, 0x07, 0x06, 0x05), LE));
        assertEquals(0x05060708, ByteConversions.toInt(b(0x81, 0xF2, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08), 4, BE));
    }

    @Test
    void testLong() {
        assertArrayEquals(b(0x81, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0xF8), ByteConversions.toBytes(0x81020304050607F8L, BE));
        assertArrayEquals(b(0xF8, 0x07, 0x06, 0x05, 0x04, 0x03, 0x02, 0x81), ByteConversions.toBytes(0x81020304050607F8L, LE));
        assertEquals(0x81020304050607F8L, ByteConversions.toLong(b(0xF8, 0x07, 0x06, 0x05, 0x04, 0x03, 0x02, 0x81), LE));
        assertArrayEquals(new long[] { 0x0102030405060708L, 0x1112131415161718L },
                ByteConversions.toLongs(b(1, 2, 3, 4, 5, 6, 7, 8, 0x11, 0x12, 0x13, 0x14, 0x15, 0x16, 0x17, 0x18), BE));
    }

    @Test
    void testFloats() {
        // -1.5f = 0xBFC00000, 3.0e-38f ha mantissa piena: 0x01235FAB (valore fissato via bit pattern)
        final float f2 = Float.intBitsToFloat(0x01235FAB);
        final float[] v = { -1.5f, f2 };
        assertArrayEquals(b(0xBF, 0xC0, 0x00, 0x00, 0x01, 0x23, 0x5F, 0xAB), ByteConversions.toBytes(v, BE));
        assertArrayEquals(b(0x00, 0x00, 0xC0, 0xBF, 0xAB, 0x5F, 0x23, 0x01), ByteConversions.toBytes(v, LE));
        assertEquals(f2, ByteConversions.toFloat(b(0xAB, 0x5F, 0x23, 0x01), LE));
        assertEquals(f2, ByteConversions.toFloat(b(0x01, 0x23, 0x5F, 0xAB), BE));
        assertArrayEquals(v, ByteConversions.toFloats(b(0x00, 0x00, 0xC0, 0xBF, 0xAB, 0x5F, 0x23, 0x01), LE));
    }

    @Test
    void testDoubles() {
        // -2.5 = 0xC004000000000000; secondo valore con tutti i byte diversi
        final double d2 = Double.longBitsToDouble(0x0123456789ABCDEFL);
        final double[] v = { -2.5, d2 };
        assertArrayEquals(b(0xC0, 0x04, 0, 0, 0, 0, 0, 0, 0x01, 0x23, 0x45, 0x67, 0x89, 0xAB, 0xCD, 0xEF), ByteConversions.toBytes(v, BE));
        assertArrayEquals(b(0, 0, 0, 0, 0, 0, 0x04, 0xC0, 0xEF, 0xCD, 0xAB, 0x89, 0x67, 0x45, 0x23, 0x01), ByteConversions.toBytes(v, LE));
        assertEquals(d2, ByteConversions.toDouble(b(0xEF, 0xCD, 0xAB, 0x89, 0x67, 0x45, 0x23, 0x01), LE));
        assertEquals(d2, ByteConversions.toDouble(b(0x01, 0x23, 0x45, 0x67, 0x89, 0xAB, 0xCD, 0xEF), BE));
    }

    @Test
    void testRationals() {
        final RationalNumber[] v = { new RationalNumber(0x81F20304, 0x05060708), new RationalNumber(0x11121314, 0x15161718) };
        final byte[] be = b(0x81, 0xF2, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08, 0x11, 0x12, 0x13, 0x14, 0x15, 0x16, 0x17, 0x18);
        final byte[] le = b(0x04, 0x03, 0xF2, 0x81, 0x08, 0x07, 0x06, 0x05, 0x14, 0x13, 0x12, 0x11, 0x18, 0x17, 0x16, 0x15);
        assertArrayEquals(be, ByteConversions.toBytes(v, BE));
        assertArrayEquals(le, ByteConversions.toBytes(v, LE));
        final RationalNumber[] back = ByteConversions.toRationals(le, LE, false);
        assertEquals(0x81F20304, back[0].numerator);
        assertEquals(0x05060708, back[0].divisor);
        assertEquals(0x11121314, back[1].numerator);
        assertEquals(0x15161718, back[1].divisor);
        // unsigned: il numeratore 0x81F20304 va interpretato come 2180121348
        assertEquals((0x81F20304L & 0xFFFFFFFFL) / (double) 0x05060708, ByteConversions.toRational(be, BE, true).doubleValue(), 1e-12);
    }
}
