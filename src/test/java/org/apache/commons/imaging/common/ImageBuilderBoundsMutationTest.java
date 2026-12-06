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

import java.awt.image.BufferedImage;
import java.awt.image.RasterFormatException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Lab 4 (mutation testing): limiti esatti di {@code ImageBuilder.getSubimage}. Il sottorettangolo che tocca il bordo e' valido; uno
 * spostato di un pixel no. Si verifica anche il messaggio, perche' alcune condizioni sono ridondanti (x == width viola sia
 * {@code x >= width} sia {@code x + w > width}) e solo il messaggio distingue quale controllo ha scattato.
 */
class ImageBuilderBoundsMutationTest {

    private static ImageBuilder builder() {
        final ImageBuilder ib = new ImageBuilder(10, 8, false);
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 10; x++) {
                ib.setRgb(x, y, 0xff000000 | y << 8 | x);
            }
        }
        return ib;
    }

    @Test
    void testSubimageTouchingTheBordersIsValid() {
        final BufferedImage whole = builder().getSubimage(0, 0, 10, 8);
        assertEquals(10, whole.getWidth());
        assertEquals(8, whole.getHeight());
        final BufferedImage corner = builder().getSubimage(9, 7, 1, 1);
        assertEquals(0xff000709, corner.getRGB(0, 0));
        final BufferedImage strip = builder().getSubimage(4, 6, 6, 2);
        assertEquals(0xff000604, strip.getRGB(0, 0));
        assertEquals(0xff000709, strip.getRGB(5, 1));
    }

    @ParameterizedTest
    @CsvSource({ "0, 0, 0, 1, negative or zero subimage width", "0, 0, 1, 0, negative or zero subimage height",
            "10, 0, 1, 1, subimage x is outside raster", "-1, 0, 1, 1, subimage x is outside raster",
            "5, 0, 6, 1, subimage (x+width) is outside raster", "0, 8, 1, 1, subimage y is outside raster",
            "0, -1, 1, 1, subimage y is outside raster", "0, 3, 1, 6, subimage (y+height) is outside raster" })
    void testSubimageOutsideRasterIsRejected(final int x, final int y, final int w, final int h, final String message) {
        final RasterFormatException e = assertThrows(RasterFormatException.class, () -> builder().getSubimage(x, y, w, h));
        assertEquals(message, e.getMessage());
    }
}
