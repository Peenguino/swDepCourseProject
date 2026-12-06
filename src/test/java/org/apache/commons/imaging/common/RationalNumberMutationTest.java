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
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Lab 4 (mutation testing): limiti di {@link RationalNumber#factoryMethod(long, long)} (troncamento solo FUORI dal range int) e
 * approssimazione di {@link RationalNumber#valueOf(double)} su frazioni con rappresentazione minima nota.
 */
class RationalNumberMutationTest {

    @ParameterizedTest
    @CsvSource({
            // n, d, expected numerator, expected divisor
            "3, 6, 1, 2", // riduzione ai minimi termini, nessun troncamento
            "2147483647, 2, 2147483647, 2", // n == Integer.MAX_VALUE: ancora nel range, NON va troncato
            "-2147483648, 3, -2147483648, 3", // n == Integer.MIN_VALUE: nel range
            "2, 2147483647, 2, 2147483647", // d == Integer.MAX_VALUE
            "8589934592, 12884901888, 2, 3", // 2^33 / (3*2^32): troncamento a destra fino a rientrare, poi riduzione
            "-8589934592, 12884901888, -2, 3" })
    void testFactoryMethodRangeBoundaries(final long n, final long d, final int expNum, final int expDiv) {
        final RationalNumber r = RationalNumber.factoryMethod(n, d);
        assertEquals(expNum, r.numerator, "numerator");
        assertEquals(expDiv, r.divisor, "divisor");
    }

    @ParameterizedTest
    @CsvSource({
            // value, numerator, divisor
            "0.5, 1, 2", "0.75, 3, 4", "2.5, 5, 2", "3.0, 3, 1", "0.2, 1, 5", "0.125, 1, 8", "-0.125, -1, 8", "1.75, 7, 4", "0.4, 2, 5",
            "0.6, 3, 5", "7.0, 7, 1", "2147483647.0, 2147483647, 1", "-2147483647.0, -2147483647, 1" })
    void testValueOfExactFractions(final double value, final int num, final int div) {
        final RationalNumber r = RationalNumber.valueOf(value);
        assertEquals(num, r.numerator, "numerator of " + value);
        assertEquals(div, r.divisor, "divisor of " + value);
    }

    @ParameterizedTest
    @CsvSource({ "0.3333333333333333, 1, 3", "0.6666666666666666, 2, 3", "3.142857142857143, 22, 7", "0.14285714285714285, 1, 7",
            "1.4142135623730951, -1, -1", "0.001, 1, 1000", "123.456, -1, -1" })
    void testValueOfApproximation(final double value, final int num, final int div) {
        final RationalNumber r = RationalNumber.valueOf(value);
        assertTrue(Math.abs(r.doubleValue() - value) <= 1e-8, value + " -> " + r);
        if (num != -1) {
            assertEquals(num, r.numerator, "numerator of " + value);
            assertEquals(div, r.divisor, "divisor of " + value);
        }
    }
}
