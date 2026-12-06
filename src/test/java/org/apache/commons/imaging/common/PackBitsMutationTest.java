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
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.util.Arrays;

import org.apache.commons.imaging.ImagingException;
import org.junit.jupiter.api.Test;

/**
 * Lab 4 (mutation testing): PackBits verificato contro l'esempio della specifica (Apple Technical Note TN1023), non solo in
 * round-trip, piu' i limiti delle run (lunghezza 2/3, run e literal da 128 byte).
 */
class PackBitsMutationTest {

    private static byte[] b(final int... values) {
        final byte[] r = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            r[i] = (byte) values[i];
        }
        return r;
    }

    /** Esempio di TN1023. */
    private static final byte[] UNPACKED = b(0xAA, 0xAA, 0xAA, 0x80, 0x00, 0x2A, 0xAA, 0xAA, 0xAA, 0xAA, 0x80, 0x00, 0x2A, 0x22, 0xAA, 0xAA,
            0xAA, 0xAA, 0xAA, 0xAA, 0xAA, 0xAA, 0xAA, 0xAA);
    private static final byte[] PACKED = b(0xFE, 0xAA, 0x02, 0x80, 0x00, 0x2A, 0xFD, 0xAA, 0x03, 0x80, 0x00, 0x2A, 0x22, 0xF7, 0xAA);

    @Test
    void testSpecificationExample() throws IOException {
        assertArrayEquals(UNPACKED, PackBits.decompress(PACKED, UNPACKED.length));
        assertArrayEquals(PACKED, PackBits.compress(UNPACKED));
    }

    @Test
    void testLongRunIsSplitAt128() throws IOException {
        final byte[] run = new byte[130];
        Arrays.fill(run, (byte) 7);
        // 128 ripetizioni -> header -127 (0x81); restano 2 -> header -1 (0xFF)
        assertArrayEquals(b(0x81, 7, 0xFF, 7), PackBits.compress(run));
        assertArrayEquals(run, PackBits.decompress(b(0x81, 7, 0xFF, 7), run.length));
    }

    @Test
    void testLongLiteralIsSplitAt128() throws IOException {
        final byte[] lit = new byte[129];
        for (int i = 0; i < lit.length; i++) {
            lit[i] = (byte) i;
        }
        final byte[] packed = PackBits.compress(lit);
        assertArrayEquals(lit, PackBits.decompress(packed, lit.length));
        // 128 literal (header 127) + 1 literal (header 0)
        final byte[] expected = new byte[1 + 128 + 1 + 1];
        expected[0] = 127;
        System.arraycopy(lit, 0, expected, 1, 128);
        expected[129] = 0;
        expected[130] = (byte) 128;
        assertArrayEquals(expected, packed);
    }

    @Test
    void testSingleByteAndTrailingPair() throws IOException {
        assertArrayEquals(b(0x00, 0x05), PackBits.compress(b(0x05)));
        // una ripetizione di 2 byte dopo un literal si codifica come literal (TN1023): 3 literal, non literal + run
        assertArrayEquals(b(0x02, 0x01, 0x02, 0x02), PackBits.compress(b(0x01, 0x02, 0x02)));
        // da 3 ripetizioni in su conviene la run
        assertArrayEquals(b(0x00, 0x01, 0xFE, 0x02), PackBits.compress(b(0x01, 0x02, 0x02, 0x02)));
    }

    @Test
    void testDecompressStopsAtExpectedLengthAndDetectsExhaustedSource() throws IOException {
        // run di 3 seguita da byte non richiesti: ci si ferma a expected
        assertArrayEquals(b(0x09, 0x09, 0x09), PackBits.decompress(b(0xFE, 0x09, 0x00, 0x01), 3));
        // sorgente esaurita prima di expected
        assertThrows(ImagingException.class, () -> PackBits.decompress(b(0x00, 0x01), 3));
    }
}
