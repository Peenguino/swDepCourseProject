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
package org.apache.commons.imaging.mylzw;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteOrder;

import org.junit.jupiter.api.Test;

/**
 * Lab 4 (mutation testing): il package {@code mylzw} non aveva test diretti, solo copertura indiretta dai lettori GIF/TIFF/PSD.
 * Qui l'impacchettamento dei bit e' verificato contro sequenze calcolate a mano: MSB-first (TIFF LZW, PSD) e LSB-first (GIF), con
 * codici a 9 bit come nell'LZW reale e frammenti finali non allineati al byte.
 */
class MyBitStreamsMutationTest {

    private static byte[] b(final int... values) {
        final byte[] r = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            r[i] = (byte) values[i];
        }
        return r;
    }

    private static byte[] write(final ByteOrder order, final int[][] samples) throws IOException {
        final ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (MyBitOutputStream out = new MyBitOutputStream(baos, order)) {
            for (final int[] s : samples) {
                out.writeBits(s[0], s[1]);
            }
            out.flushCache();
        }
        return baos.toByteArray();
    }

    @Test
    void testWriteMsbFirst() throws IOException {
        // 101 + 11001 = 1011_1001 (0xB9); 11 -> allineato a sinistra 1100_0000 (0xC0)
        assertArrayEquals(b(0xB9, 0xC0), write(ByteOrder.BIG_ENDIAN, new int[][] { { 0b101, 3 }, { 0b11001, 5 }, { 0b11, 2 } }));
        // 9 bit: 110101011 011001101 -> 11010101 10110011 01(000000)
        assertArrayEquals(b(0xD5, 0xB3, 0x40), write(ByteOrder.BIG_ENDIAN, new int[][] { { 0x1AB, 9 }, { 0x0CD, 9 } }));
    }

    @Test
    void testWriteLsbFirst() throws IOException {
        // 101 nei bit 0..2, 11001 nei bit 3..7 -> 1100_1101 (0xCD); 11 nei bit bassi -> 0x03
        assertArrayEquals(b(0xCD, 0x03), write(ByteOrder.LITTLE_ENDIAN, new int[][] { { 0b101, 3 }, { 0b11001, 5 }, { 0b11, 2 } }));
        // 0x1AB | 0x0CD << 9 = 0x19BAB -> AB 9B 01
        assertArrayEquals(b(0xAB, 0x9B, 0x01), write(ByteOrder.LITTLE_ENDIAN, new int[][] { { 0x1AB, 9 }, { 0x0CD, 9 } }));
    }

    @Test
    void testWriteMasksValueToSampleBits() throws IOException {
        // i bit oltre sampleBits vanno scartati
        assertArrayEquals(b(0xA0), write(ByteOrder.BIG_ENDIAN, new int[][] { { 0xFA, 4 } }));
    }

    @Test
    void testBytesWrittenCountsPartialByte() throws IOException {
        try (MyBitOutputStream out = new MyBitOutputStream(new ByteArrayOutputStream(), ByteOrder.BIG_ENDIAN)) {
            assertEquals(0, out.getBytesWritten());
            out.writeBits(0x1AB, 9);
            assertEquals(2, out.getBytesWritten()); // 1 byte completo + 1 parziale in cache
            out.write(0x55);
            assertEquals(3, out.getBytesWritten());
        }
    }

    @Test
    void testReadMsbFirst() throws IOException {
        try (MyBitInputStream in = new MyBitInputStream(new ByteArrayInputStream(b(0xD5, 0xB3, 0x40)), ByteOrder.BIG_ENDIAN, false)) {
            assertEquals(0x1AB, in.readBits(9));
            assertEquals(0x0CD, in.readBits(9));
            assertEquals(3, in.getBytesRead());
            assertEquals(0, in.readBits(6));
            assertEquals(-1, in.read());
        }
    }

    @Test
    void testReadLsbFirst() throws IOException {
        try (MyBitInputStream in = new MyBitInputStream(new ByteArrayInputStream(b(0xAB, 0x9B, 0x01)), ByteOrder.LITTLE_ENDIAN, false)) {
            assertEquals(0x1AB, in.readBits(9));
            assertEquals(0x0CD, in.readBits(9));
            assertEquals(3, in.getBytesRead());
        }
        try (MyBitInputStream in = new MyBitInputStream(new ByteArrayInputStream(b(0xCD, 0x03)), ByteOrder.LITTLE_ENDIAN, false)) {
            assertEquals(0b101, in.readBits(3));
            assertEquals(0b11001, in.readBits(5));
            assertEquals(0b11, in.readBits(2));
        }
    }

    @Test
    void testTiffLzwModeReturnsEoiAtEndOfStream() throws IOException {
        try (MyBitInputStream in = new MyBitInputStream(new ByteArrayInputStream(b(0xFF)), ByteOrder.BIG_ENDIAN, true)) {
            assertEquals(257, in.readBits(9)); // codice EOI di TIFF LZW
        }
    }

    @Test
    void testFlushCacheDiscardsPartialByte() throws IOException {
        try (MyBitInputStream in = new MyBitInputStream(new ByteArrayInputStream(b(0xF0, 0x3C)), ByteOrder.BIG_ENDIAN, false)) {
            assertEquals(0xF, in.readBits(4));
            in.flushCache();
            assertEquals(0x3C, in.read());
        }
    }

    @Test
    void testBitsToByteDepthAdjustment() throws IOException {
        try (BitsToByteInputStream in = new BitsToByteInputStream(new MyBitInputStream(new ByteArrayInputStream(b(0xA5, 0xC3)), ByteOrder.BIG_ENDIAN,
                false), 8)) {
            assertEquals(0xA0, in.readBits(4)); // 4 bit -> profondita' 8: shift a sinistra di 4
            assertEquals(0x50, in.readBits(4));
            assertEquals(0xC3, in.read());
        }
        try (BitsToByteInputStream in = new BitsToByteInputStream(new MyBitInputStream(new ByteArrayInputStream(b(0xA5)), ByteOrder.BIG_ENDIAN, false),
                4)) {
            assertEquals(0xA, in.readBits(8)); // 8 bit -> profondita' 4: shift a destra di 4
        }
    }
}
