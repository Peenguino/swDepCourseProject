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
package org.apache.commons.imaging.internal;

import java.util.Arrays;

/**
 * Provides safe arithmetic operations to avoid, for example, numeric overflows.
 *
 * @since 1.0.0-alpha4
 */
public final class SafeOperations {

    /**
     * Applies {@link Math#addExact(int, int)} to a variable length array of integers.
     *
     * @param values variable length array of integers.
     * @return The values safely added.
     */
    // Two copies of the same contract: ESC reads the \bigint one (-RAC), RAC the long one (+RAC),
    // because OpenJML 21.0.29 RAC cannot execute \sum over \bigint. The long version is still exact:
    // at most 2^31-1 elements of magnitude <= 2^31 give partial sums of magnitude < 2^62.
    /*-RAC@ public normal_behavior
      @   requires values != null && values.length >= 2;
      @   // Math::addExact fails as soon as a partial sum overflows, even when the total would fit in an int.
      @   requires (\forall int k; 1 <= k && k <= values.length;
      @               Integer.MIN_VALUE <= (\sum int j; 0 <= j && j < k; (\bigint) values[j])
      @            && (\sum int j; 0 <= j && j < k; (\bigint) values[j]) <= Integer.MAX_VALUE);
      @   ensures \result == (\sum int j; 0 <= j && j < values.length; (\bigint) values[j]);
      @ also public exceptional_behavior
      @   requires values == null || values.length < 2;
      @   signals_only IllegalArgumentException;
      @ also public exceptional_behavior
      @   requires values != null && values.length >= 2;
      @   requires (\exists int k; 1 <= k && k <= values.length;
      @               (\sum int j; 0 <= j && j < k; (\bigint) values[j]) < Integer.MIN_VALUE
      @            || (\sum int j; 0 <= j && j < k; (\bigint) values[j]) > Integer.MAX_VALUE);
      @   signals_only ArithmeticException;
      @ pure
      @*/
    /*+RAC@ public normal_behavior
      @   requires values != null && values.length >= 2;
      @   // Math::addExact fails as soon as a partial sum overflows, even when the total would fit in an int.
      @   requires (\forall int k; 1 <= k && k <= values.length;
      @               Integer.MIN_VALUE <= (\sum int j; 0 <= j && j < k; (long) values[j])
      @            && (\sum int j; 0 <= j && j < k; (long) values[j]) <= Integer.MAX_VALUE);
      @   ensures \result == (\sum int j; 0 <= j && j < values.length; (long) values[j]);
      @ also public exceptional_behavior
      @   requires values == null || values.length < 2;
      @   signals_only IllegalArgumentException;
      @ also public exceptional_behavior
      @   requires values != null && values.length >= 2;
      @   requires (\exists int k; 1 <= k && k <= values.length;
      @               (\sum int j; 0 <= j && j < k; (long) values[j]) < Integer.MIN_VALUE
      @            || (\sum int j; 0 <= j && j < k; (long) values[j]) > Integer.MAX_VALUE);
      @   signals_only ArithmeticException;
      @ pure
      @*/
    public static int add(final int /*@ nullable @*/ ... values) {
        if (values == null || values.length < 2) {
            throw new IllegalArgumentException("You must provide at least two elements to be added");
        }
        return Arrays.stream(values).reduce(0, (a, b) -> Math.addExact(a, b)); // lambda only to work around an OpenJML 21.0.29 RAC crash on method references
    }

    private SafeOperations() {
    }

}
