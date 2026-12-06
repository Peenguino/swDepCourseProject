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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteOrder;

import org.junit.jupiter.api.Test;

/**
 * Lab 4 (mutation testing): lettura multi-byte da stream. Ogni byte ha un valore diverso (0x01..0x08, piu' uno con il bit alto a 1)
 * cosi' che uno shift sbagliato, un OR sostituito da AND o due posizioni scambiate producano un risultato diverso. Il fine-stream e'
 * simulato mancando un solo byte (l'ultimo): e' il caso in cui {@code (b0 | ... | bn) < 0} non e' sostituibile con un AND.
 */
class BinaryFunctionsByteOrderMutationTest {

    private static ByteArrayInputStream in(final int... values) {
        final byte[] b = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            b[i] = (byte) values[i];
        }
        return new ByteArrayInputStream(b);
    }

    @Test
    void testRead2Bytes() throws IOException {
        assertEquals(0x81F2, BinaryFunctions.read2Bytes("n", in(0x81, 0xF2), "eof", ByteOrder.BIG_ENDIAN));
        assertEquals(0xF281, BinaryFunctions.read2Bytes("n", in(0x81, 0xF2), "eof", ByteOrder.LITTLE_ENDIAN));
        assertThrows(IOException.class, () -> BinaryFunctions.read2Bytes("n", in(0x81), "eof", ByteOrder.BIG_ENDIAN));
    }

    @Test
    void testRead3Bytes() throws IOException {
        assertEquals(0x81F203, BinaryFunctions.read3Bytes("n", in(0x81, 0xF2, 0x03), "eof", ByteOrder.BIG_ENDIAN));
        assertEquals(0x03F281, BinaryFunctions.read3Bytes("n", in(0x81, 0xF2, 0x03), "eof", ByteOrder.LITTLE_ENDIAN));
        assertThrows(IOException.class, () -> BinaryFunctions.read3Bytes("n", in(0x81, 0xF2), "eof", ByteOrder.BIG_ENDIAN));
    }

    @Test
    void testRead4Bytes() throws IOException {
        assertEquals(0x81F20304, BinaryFunctions.read4Bytes("n", in(0x81, 0xF2, 0x03, 0x04), "eof", ByteOrder.BIG_ENDIAN));
        assertEquals(0x0403F281, BinaryFunctions.read4Bytes("n", in(0x81, 0xF2, 0x03, 0x04), "eof", ByteOrder.LITTLE_ENDIAN));
        assertThrows(IOException.class, () -> BinaryFunctions.read4Bytes("n", in(0x81, 0xF2, 0x03), "eof", ByteOrder.BIG_ENDIAN));
    }

    @Test
    void testRead8Bytes() throws IOException {
        final int[] bytes = { 0x81, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0xF8 };
        assertEquals(0x81020304050607F8L, BinaryFunctions.read8Bytes("n", in(bytes), "eof", ByteOrder.BIG_ENDIAN));
        assertEquals(0xF807060504030281L, BinaryFunctions.read8Bytes("n", in(bytes), "eof", ByteOrder.LITTLE_ENDIAN));
    }

    /** Tutti i byte a zero sono un valore valido: il controllo EOF e' {@code < 0}, non {@code <= 0}. */
    @Test
    void testReadAllZeroBytesIsNotEndOfStream() throws IOException {
        assertEquals(0, BinaryFunctions.read2Bytes("n", in(0, 0), "eof", ByteOrder.BIG_ENDIAN));
        assertEquals(0, BinaryFunctions.read3Bytes("n", in(0, 0, 0), "eof", ByteOrder.BIG_ENDIAN));
        assertEquals(0, BinaryFunctions.read4Bytes("n", in(0, 0, 0, 0), "eof", ByteOrder.BIG_ENDIAN));
        assertEquals(0L, BinaryFunctions.read8Bytes("n", in(0, 0, 0, 0, 0, 0, 0, 0), "eof", ByteOrder.BIG_ENDIAN));
    }

    @Test
    void testRead8BytesMissingAnySingleByteFails() {
        // stream di 7 byte: manca solo l'ultimo, gli altri sono positivi
        assertThrows(IOException.class, () -> BinaryFunctions.read8Bytes("n", in(1, 2, 3, 4, 5, 6, 7), "eof", ByteOrder.BIG_ENDIAN));
        assertThrows(IOException.class, () -> BinaryFunctions.read8Bytes("n", in(1, 2, 3, 4, 5, 6, 7), "eof", ByteOrder.LITTLE_ENDIAN));
    }
}
