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
package org.apache.commons.imaging.color;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Lab 4 (mutation testing): contratto e qualita' di {@code hashCode()} delle classi colore.
 * <p>
 * I test esistenti verificano solo che due copie identiche abbiano lo stesso hash: un hashCode costante o che ignora un componente
 * li supera comunque. Qui si verifica che ogni componente, e la sua posizione, contribuisca all'hash. Si usano valori interi
 * (1.0, 2.0, ...) perche' la loro rappresentazione IEEE 754 ha i 32 bit bassi a zero: e' il caso in cui un hash che non ripiega
 * i 32 bit alti ({@code bits ^ bits >>> 32}) collassa. Non si fissa il valore esatto dell'hash, che non fa parte del contratto.
 * </p>
 */
class ColorHashCodeContractTest {

    static Stream<Arguments> colorClasses() {
        return Stream.of(
                Arguments.of("CieLab", (Function<double[], Object>) v -> new ColorCieLab(v[0], v[1], v[2]), 3),
                Arguments.of("CieLch", (Function<double[], Object>) v -> new ColorCieLch(v[0], v[1], v[2]), 3),
                Arguments.of("CieLuv", (Function<double[], Object>) v -> new ColorCieLuv(v[0], v[1], v[2]), 3),
                Arguments.of("Cmy", (Function<double[], Object>) v -> new ColorCmy(v[0], v[1], v[2]), 3),
                Arguments.of("Cmyk", (Function<double[], Object>) v -> new ColorCmyk(v[0], v[1], v[2], v[3]), 4),
                Arguments.of("Din99Lab", (Function<double[], Object>) v -> new ColorDin99Lab(v[0], v[1], v[2]), 3),
                Arguments.of("Hsl", (Function<double[], Object>) v -> new ColorHsl(v[0], v[1], v[2]), 3),
                Arguments.of("Hsv", (Function<double[], Object>) v -> new ColorHsv(v[0], v[1], v[2]), 3),
                Arguments.of("HunterLab", (Function<double[], Object>) v -> new ColorHunterLab(v[0], v[1], v[2]), 3),
                Arguments.of("Xyz", (Function<double[], Object>) v -> new ColorXyz(v[0], v[1], v[2]), 3));
    }

    private static double[] base(final int n) {
        final double[] v = new double[n];
        for (int i = 0; i < n; i++) {
            v[i] = i + 1; // 1.0, 2.0, 3.0, (4.0)
        }
        return v;
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("colorClasses")
    void testEqualObjectsHaveEqualHash(final String name, final Function<double[], Object> factory, final int n) {
        final Object a = factory.apply(base(n));
        final Object b = factory.apply(base(n));
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("colorClasses")
    void testEveryComponentContributesToHash(final String name, final Function<double[], Object> factory, final int n) {
        final int h = factory.apply(base(n)).hashCode();
        for (int i = 0; i < n; i++) {
            final double[] changed = base(n);
            changed[i] = 8.0; // stessi 32 bit bassi (zero), diversi bit alti
            assertNotEquals(h, factory.apply(changed).hashCode(), name + ": component " + i + " ignored by hashCode");
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("colorClasses")
    void testComponentOrderMattersForHash(final String name, final Function<double[], Object> factory, final int n) {
        final double[] reversed = new double[n];
        for (int i = 0; i < n; i++) {
            reversed[i] = n - i;
        }
        assertNotEquals(factory.apply(base(n)).hashCode(), factory.apply(reversed).hashCode(), name + ": hash is order-insensitive");
    }
}
