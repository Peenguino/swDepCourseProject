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

import org.apache.commons.imaging.ImagingException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Lab 4 (mutation testing): escape C ottali ed esadecimali di {@link BasicCParser#unescapeString(StringBuilder, String)} (usato dal
 * parser XPM). Nessun file XPM di test contiene escape ottali, quindi {@code appendOct} non era mai eseguito (mutanti NO_COVERAGE).
 * Valori attesi secondo lo standard C (ISO/IEC 9899, 6.4.4.4): un escape ottale consuma al massimo 3 cifre 0..7.
 */
class BasicCParserEscapeTest {

    private static String unescape(final String s) throws ImagingException {
        final StringBuilder sb = new StringBuilder();
        BasicCParser.unescapeString(sb, s);
        return sb.toString();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = { //
            "\"\\101\"|A", // 3 cifre
            "\"a\\101b\"|aAb", //
            "\"\\1234\"|S4", // massimo 3 cifre: 0123 = 'S', il '4' e' un carattere normale
            "\"\\60x\"|0x", // 2 cifre: 060 = '0'
            "\"\\x41\"|A", //
            "\"\\x7a!\"|z!" })
    void testEscapes(final String input, final String expected) throws ImagingException {
        assertEquals(expected, unescape(input));
    }

    @Test
    void testOctalEscapeStopsAtNonOctalDigit() throws ImagingException {
        // '8' non e' una cifra ottale: escape di 1 sola cifra (fuori da @CsvSource, che rimuoverebbe il carattere di controllo)
        assertEquals("\u0006" + "8", unescape("\"\\68\""));
    }

    @ParameterizedTest
    @ValueSource(strings = { "\"\\x4\"", "\"\\x\"", "\"\\xZZ\"" })
    void testInvalidHexEscapes(final String input) {
        assertThrows(ImagingException.class, () -> unescape(input));
    }
}
