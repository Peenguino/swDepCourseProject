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
package org.apache.commons.imaging.palette;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.image.BufferedImage;
import java.util.function.IntUnaryOperator;

import org.apache.commons.imaging.ImagingException;
import org.junit.jupiter.api.Test;

/**
 * Lab 4 (mutation testing): {@link Dithering#applyFloydSteinbergDithering} confrontato pixel per pixel con un oracolo indipendente
 * ({@code workingNotes/mutation/dithering_oracle.py}): Floyd-Steinberg standard, pesi 7/16 (destra), 3/16 (basso-sinistra), 5/16
 * (basso), 1/16 (basso-destra), divisione intera troncata e clamp 0..255.
 * <p>
 * I test esistenti verificavano solo che l'output usasse colori della palette: un errore sui pesi o sulla propagazione passava.
 * </p>
 */
class DitheringOracleTest {

    /** Palette "funzionale": l'indice e' il colore stesso, l'entry e' il colore quantizzato. */
    private static Palette palette(final IntUnaryOperator quantizer) {
        return new Palette() {
            @Override
            public int getEntry(final int index) {
                return quantizer.applyAsInt(index);
            }

            @Override
            public int getPaletteIndex(final int rgb) {
                return rgb;
            }

            @Override
            public int length() {
                return Integer.MAX_VALUE;
            }
        };
    }

    private static int[][] dither(final int[][] pixels, final Palette palette) throws ImagingException {
        final int h = pixels.length;
        final int w = pixels[0].length;
        final BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                image.setRGB(x, y, pixels[y][x]);
            }
        }
        Dithering.applyFloydSteinbergDithering(image, palette);
        final int[][] out = new int[h][w];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out[y][x] = image.getRGB(x, y);
            }
        }
        return out;
    }

    private static void assertImage(final int[][] expected, final int[][] actual) {
        for (int y = 0; y < expected.length; y++) {
            for (int x = 0; x < expected[y].length; x++) {
                assertEquals(Integer.toHexString(expected[y][x]), Integer.toHexString(actual[y][x]), "pixel (" + x + ", " + y + ")");
            }
        }
    }

    /** Scenario 1: 8 colori, ogni canale a 0 o 255. */
    @Test
    void testBinaryChannelPalette() throws ImagingException {
        final int[][] in = { { 0xFF7F3C90, 0xFF10F080, 0xFFC8C8C8, 0xFF402010 }, { 0xFF808080, 0xFF7F7F7F, 0xFFFF0001, 0xFF0A64C8 },
                { 0xFF336699, 0xFFCC9966, 0xFF999999, 0xFF606060 } };
        final int[][] expected = {
            { 0xFF0000FF, 0xFF00FF00, 0xFFFFFFFF, 0xFF000000 },
            { 0xFFFFFF00, 0xFF0000FF, 0xFFFF0000, 0xFF0000FF },
            { 0xFF0000FF, 0xFFFFFF00, 0xFFFFFFFF, 0xFF000000 },
        };
        final Palette p = palette(rgb -> 0xFF000000 | ((rgb >> 16 & 0xff) >= 128 ? 0xFF0000 : 0) | ((rgb >> 8 & 0xff) >= 128 ? 0xFF00 : 0)
                | ((rgb & 0xff) >= 128 ? 0xFF : 0));
        assertImage(expected, dither(in, p));
    }

    /** Scenario 2: ogni canale (alpha compreso) troncato al multiplo di 16: l'errore e' quasi sempre non nullo in tutti i canali. */
    @Test
    void testFloor16PaletteIncludingAlpha() throws ImagingException {
        final int[] flatIn = {
            0xACDC167E, 0xCF0427DF, 0xB8651C2C, 0xADAA96F5, 0xB91F1C8A, 0xC5AD62FB, 0x9E1DCF18, 0xDA5AAD71,
            0xEEDA7756, 0xE7E533D7, 0x89ACC4C4, 0xDF1BAFAD, 0xE51EB2E2, 0xEC5F3673, 0xD2136930, 0xB37099A9,
            0xB6791B2E, 0x8D6CC6CF, 0xD0FDE85C, 0xCE102765, 0xF8FFBC3A, 0x811900EB, 0xDCAF2E48, 0xA960D4E1,
            0xC41D6206, 0x8104C0C7, 0xCDACE6F4, 0xBCB4DE1D, 0xB11D9892, 0xC402A263, 0xFC2B7E60, 0xFE463F19,
            0xD778ABDE, 0x837301BF, 0xC13A208C, 0xE7F2B3D5, 0xCFDFA7EA, 0xF55FFADB, 0xF2AEB978, 0xF0B7B851,
            0xB10858B6, 0xD35969B7, 0xEAD1F524, 0x91EE888D, 0x94394A42, 0xD410EA53, 0xFFCB3F90, 0xC1482089,
        };
        final int[] flatOut = {
            0xA0D01070, 0xD00020E0, 0xB0601020, 0xB0A090F0, 0xB0202080, 0xC0A060F0, 0xA020C010, 0xD050B070,
            0xF0D07050, 0xE0E030D0, 0x80B0C0D0, 0xE020B0B0, 0xE020B0E0, 0xF0603070, 0xD0107030, 0xB07090A0,
            0xB0701030, 0x9070D0D0, 0xD0F0E050, 0xD0102060, 0xF0F0C040, 0x802000E0, 0xD0B03050, 0xB060D0E0,
            0xC0206000, 0x8000C0C0, 0xD0B0E0F0, 0xB0B0E020, 0xB0209090, 0xC000A060, 0xF0208060, 0xF0404010,
            0xD070A0E0, 0x807000C0, 0xC0302090, 0xE0F0B0D0, 0xD0E0A0E0, 0xF060F0E0, 0xF0B0B070, 0xF0B0B050,
            0xB00050B0, 0xD06070B0, 0xF0D0F020, 0x90F09090, 0x90305040, 0xD010F050, 0xF0C04090, 0xC0502080,
        };
        final int[][] in = new int[6][8];
        final int[][] expected = new int[6][8];
        for (int i = 0; i < flatIn.length; i++) {
            in[i / 8][i % 8] = flatIn[i];
            expected[i / 8][i % 8] = flatOut[i];
        }
        assertImage(expected, dither(in, palette(rgb -> rgb & 0xF0F0F0F0)));
    }
}
