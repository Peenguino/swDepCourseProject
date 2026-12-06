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
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.aggregator.ArgumentsAccessor;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Lab 4 (mutation testing): verifica le conversioni di {@link ColorConversions} contro un oracolo INDIPENDENTE.
 * <p>
 * I test esistenti usano round-trip (RGB -&gt; X -&gt; RGB) che, arrotondando a interi 0..255, assorbono gli errori, oppure usano il
 * metodo sotto test come oracolo di se stesso. I valori attesi qui sono calcolati da {@code workingNotes/mutation/color_oracle.py}
 * con le formule standard (sRGB IEC 61966-2-1, D65/2 gradi, CIE 1976 L*a*b* e L*u*v*, Hunter Lab, DIN 6176 DIN99/DIN99o) e
 * verificati contro valori pubblicati (es. sRGB rosso = L*a*b* 53.24, 80.09, 67.20).
 * </p>
 */
class ColorConversionsOracleTest {

    /** Tolleranza per le grandezze colorimetriche (ordine di grandezza 0..100). */
    private static final double EPS = 1e-6;

    /** Tolleranza per i round-trip inversi, che passano per pow/log/exp. */
    private static final double EPS_INV = 1e-6;

    private static void assertColor(final double[] expected, final double[] actual, final double eps, final String what) {
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], actual[i], eps, what + " component " + i);
        }
    }

    private static double[] d(final ArgumentsAccessor a, final int from, final int n) {
        final double[] r = new double[n];
        for (int i = 0; i < n; i++) {
            r[i] = a.getDouble(from + i);
        }
        return r;
    }

    // rgb, X, Y, Z, L, a, b, C, h, Lu, u, v, HL, Ha, Hb, d99L, d99a, d99b, d99oL, d99oa, d99ob, hslH, hslS, hslL, hsvS
    @ParameterizedTest
    @CsvSource({
            "0xFF0000, 41.24564, 21.26729, 1.93339, 53.2407941413, 80.0924595964, 67.2031965159, 104.5517656769, 39.9990106125, 53.2407941413, 175.0150299469, 37.7564290204, 46.1164721114, 78.9429638331, 29.7958526312, 64.4046033291, 36.1753249141, 11.2738806956, 57.2927869407, 39.4986510806, 30.5181647822, 0.0, 1.0, 0.5, 1.0",
            "0x3C8DBC, 20.461931284, 23.6390507992, 51.0516145707, 55.7245778074, -9.4903269418, -31.711453685, 33.1010966628, 253.3390692161, 55.7245778074, -31.0664653039, -47.4874680219, 48.6200069922, -9.9625480462, -28.2212355949, 66.6298042777, -11.7666222962, -12.849142632, 59.7188860645, -10.18351371, -25.2167012052, 0.5611979167, 0.5161290323, 0.4862745098, 0.6808510638",
            "0x050A0F, 0.2573239729, 0.2838216337, 0.4930680162, 2.5637502931, -0.5095928758, -2.6323365699, 2.6812088162, 259.0436635736, 2.5637502931, -0.8703658583, -1.4053805126, 5.327491283, -0.7013538914, -1.7581424023, 4.1895740896, -1.1621533817, -1.5996105197, 3.0212139049, -1.061032893, -3.6542468451, 0.5833333333, 0.5, 0.0392156863, 0.6666666667",
            "0xC08040, 30.3849495804, 27.0176587125, 8.4641612356, 58.9906687139, 18.6467294251, 43.9374917153, 47.7305321203, 67.0040102806, 58.9906687139, 50.4451212211, 45.3033602895, 51.9785135537, 13.3828995455, 26.7301985999, 69.4862111847, 17.2284012312, 14.8948441028, 62.8799045417, 15.9169256464, 29.703103773, 0.0833333333, 0.5039370079, 0.5019607843, 0.6666666667",
            "0x90D020, 34.3181611785, 51.1443089942, 9.4299362185, 76.766341144, -43.8151286258, 71.4549505105, 83.8187058415, 121.5160155793, 76.766341144, -32.339743381, 86.2164903535, 71.5152494187, -39.4945459407, 42.242748725, 83.8063365623, -10.7999512126, 27.2307961628, 79.5295980749, -22.6776051964, 35.4101679821, 0.2272727273, 0.7333333333, 0.4705882353, 0.8461538462",
            "0x20E060, 29.3602080767, 54.4591632392, 20.0283179522, 78.7287145261, -70.3184503079, 49.5823393247, 86.041227482, 144.8119008601, 78.7287145261, -69.8640806118, 74.1508740748, 73.7964519738, -58.1268653228, 35.5662418065, 85.2743789967, -24.1244971586, 20.9944448959, 81.3129400732, -37.4801495979, 22.0495930666, 0.3888888889, 0.7559055118, 0.5019607843, 0.8571428571",
            "0x8040C0, 20.2477113248, 12.0617678701, 51.1203999736, 41.3141221081, 51.5742768092, -56.6268179529, 76.5930972076, 312.3264674611, 41.3141221081, 16.4360211015, -87.0850459205, 34.7300559604, 43.2883579548, -62.9600126765, 53.0126747231, 16.6010350096, -23.4854299637, 45.3652379198, 28.9394737061, -28.4995119507, 0.75, 0.5039370079, 0.5019607843, 0.6666666667",
            "0xD02090, 31.564757466, 16.4603689373, 27.8950948053, 47.57277624, 72.230664433, -17.4158037781, 74.300599632, 346.4439462062, 47.57277624, 93.2568434563, -36.6592652277, 40.5713802295, 67.8740685692, -12.3652274721, 59.1437427128, 29.2898239401, -11.6264633422, 51.6827281282, 41.5237138638, -6.1562286495, 0.8939393939, 0.7333333333, 0.4705882353, 0.8461538462",
    })
    void testForwardAndInverseConversionsAgainstOracle(final ArgumentsAccessor a) {
        final int rgb = Integer.decode(a.getString(0));
        final double[] xyz = d(a, 1, 3);
        final double[] lab = d(a, 4, 3);
        final double[] lch = { lab[0], a.getDouble(7), a.getDouble(8) };
        final double[] luv = d(a, 9, 3);
        final double[] hunter = d(a, 12, 3);
        final double[] din99 = d(a, 15, 3);
        final double[] din99o = d(a, 18, 3);
        final double[] hsl = d(a, 21, 3);
        final double[] hsv = { hsl[0], a.getDouble(24), Math.max(rgb >> 16 & 0xff, Math.max(rgb >> 8 & 0xff, rgb & 0xff)) / 255.0 };
        final int argb = 0xff000000 | rgb;

        // forward
        final ColorXyz cXyz = ColorConversions.convertRgbToXyz(rgb);
        assertColor(xyz, new double[] { cXyz.x, cXyz.y, cXyz.z }, EPS, "RGB->XYZ");
        final ColorCieLab cLab = ColorConversions.convertXyzToCieLab(cXyz);
        assertColor(lab, new double[] { cLab.l, cLab.a, cLab.b }, EPS, "XYZ->Lab");
        final ColorCieLch cLch = ColorConversions.convertCieLabToCieLch(cLab);
        assertColor(lch, new double[] { cLch.l, cLch.c, cLch.h }, EPS, "Lab->LCh");
        final ColorCieLuv cLuv = ColorConversions.convertXyzToCieLuv(cXyz);
        assertColor(luv, new double[] { cLuv.l, cLuv.u, cLuv.v }, EPS, "XYZ->Luv");
        final ColorHunterLab cHunter = ColorConversions.convertXyzToHunterLab(cXyz);
        assertColor(hunter, new double[] { cHunter.l, cHunter.a, cHunter.b }, EPS, "XYZ->HunterLab");
        final ColorDin99Lab cDin99 = ColorConversions.convertCieLabToDin99bLab(cLab);
        assertColor(din99, new double[] { cDin99.l99, cDin99.a99, cDin99.b99 }, EPS, "Lab->DIN99");
        final ColorDin99Lab cDin99o = ColorConversions.convertCieLabToDin99oLab(cLab);
        assertColor(din99o, new double[] { cDin99o.l99, cDin99o.a99, cDin99o.b99 }, EPS, "Lab->DIN99o");
        final ColorHsl cHsl = ColorConversions.convertRgbToHsl(rgb);
        assertColor(hsl, new double[] { cHsl.h, cHsl.s, cHsl.l }, EPS, "RGB->HSL");
        final ColorHsv cHsv = ColorConversions.convertRgbToHsv(rgb);
        assertColor(hsv, new double[] { cHsv.h, cHsv.s, cHsv.v }, EPS, "RGB->HSV");

        // inverse: input = valori dell'oracolo (non l'output della libreria), atteso = valori dell'oracolo
        final ColorXyz labXyz = ColorConversions.convertCieLabToXyz(lab[0], lab[1], lab[2]);
        assertColor(xyz, new double[] { labXyz.x, labXyz.y, labXyz.z }, EPS_INV, "Lab->XYZ");
        final ColorCieLab lchLab = ColorConversions.convertCieLchToCieLab(lch[0], lch[1], lch[2]);
        assertColor(lab, new double[] { lchLab.l, lchLab.a, lchLab.b }, EPS_INV, "LCh->Lab");
        final ColorXyz luvXyz = ColorConversions.convertCieLuvToXyz(luv[0], luv[1], luv[2]);
        assertColor(xyz, new double[] { luvXyz.x, luvXyz.y, luvXyz.z }, EPS_INV, "Luv->XYZ");
        final ColorXyz hunterXyz = ColorConversions.convertHunterLabToXyz(hunter[0], hunter[1], hunter[2]);
        assertColor(xyz, new double[] { hunterXyz.x, hunterXyz.y, hunterXyz.z }, EPS_INV, "HunterLab->XYZ");
        final ColorCieLab din99Lab = ColorConversions.convertDin99bLabToCieLab(din99[0], din99[1], din99[2]);
        assertColor(lab, new double[] { din99Lab.l, din99Lab.a, din99Lab.b }, EPS_INV, "DIN99->Lab");
        final ColorCieLab din99oLab = ColorConversions.convertDin99oLabToCieLab(din99o[0], din99o[1], din99o[2]);
        assertColor(lab, new double[] { din99oLab.l, din99oLab.a, din99oLab.b }, EPS_INV, "DIN99o->Lab");
        assertEquals(argb, ColorConversions.convertXyzToRgb(xyz[0], xyz[1], xyz[2]), "XYZ->RGB");
        assertEquals(argb, ColorConversions.convertHslToRgb(hsl[0], hsl[1], hsl[2]), "HSL->RGB");
        assertEquals(argb, ColorConversions.convertHsvToRgb(hsv[0], hsv[1], hsv[2]), "HSV->RGB");
    }

    /**
     * {@code convertCieLabToArgbTest} (usato dai lettori TIFF/PSD CIELab) era verificato solo usando se stesso come oracolo. L, a, b
     * interi come nei file (L in 0..255), matrice XYZ->sRGB a 4 cifre.
     */
    @ParameterizedTest
    @CsvSource({
            "136, 80, 67, 0xFFFF0201",
            "142, -10, -30, 0xFF3F8DB9",
            "20, 5, -5, 0xFF1B151E",
            "200, -60, 40, 0xFF4DDC74",
            "90, 30, -70, 0xFF004AC5",
    })
    void testCieLabIntToArgbAgainstOracle(final int l, final int a, final int b, final String expected) {
        assertEquals(Integer.toHexString(Long.decode(expected).intValue()), Integer.toHexString(ColorConversions.convertCieLabToArgbTest(l, a, b)));
    }

    /** CMYK: K = 1 - max(R,G,B), C = (1 - R - K) / (1 - K) (formula standard), incluso il caso degenere del nero (K = 1). */
    @ParameterizedTest
    @CsvSource({
            // rgb, c, m, y, k
            "0x3C8DBC, 0.6808510638297872, 0.25, 0.0, 0.2627450980392157",
            "0xC08040, 0.0, 0.3333333333333333, 0.6666666666666666, 0.24705882352941178",
            "0x000000, 0.0, 0.0, 0.0, 1.0",
            "0xFFFFFF, 0.0, 0.0, 0.0, 0.0",
            "0x00FF80, 1.0, 0.0, 0.4980392156862745, 0.0" })
    void testCmykAgainstOracle(final String rgbHex, final double c, final double m, final double y, final double k) {
        final int rgb = Integer.decode(rgbHex);
        final ColorCmyk cmyk = ColorConversions.convertCmyToCmyk(ColorConversions.convertRgbToCmy(rgb));
        assertColor(new double[] { c, m, y, k }, new double[] { cmyk.c, cmyk.m, cmyk.y, cmyk.k }, 1e-9, "CMY->CMYK");
        assertEquals(0xff000000 | rgb, ColorConversions.convertCmykToRgb((int) Math.round(c * 255), (int) Math.round(m * 255),
                (int) Math.round(y * 255), (int) Math.round(k * 255)));
    }

    /** Formula Adobe: R = 255 - min(255, C + K), con clamp a 0. */
    @Test
    void testCmykToRgbAdobe() {
        assertEquals(0xff9b5a1e, ColorConversions.convertCmykToRgbAdobe(80, 145, 205, 20));
        assertEquals(0xff000000, ColorConversions.convertCmykToRgbAdobe(200, 200, 200, 100)); // clamp
        assertEquals(0xffffffff, ColorConversions.convertCmykToRgbAdobe(0, 0, 0, 0));
    }

    @Test
    void testAngleConversions() {
        assertEquals(Math.PI, ColorConversions.degree2radian(180), 1e-12);
        assertEquals(Math.PI / 2, ColorConversions.degree2radian(90), 1e-12);
        assertEquals(180, ColorConversions.radian2degree(Math.PI), 1e-12);
        assertEquals(45, ColorConversions.radian2degree(Math.PI / 4), 1e-12);
    }

    /** L'angolo h di LCh appartiene a [0, 360): sull'asse a* positivo (b* = 0) vale 0, non 360. */
    @Test
    void testLchHueRange() {
        assertEquals(0.0, ColorConversions.convertCieLabToCieLch(50, 10, 0).h, 0.0);
        assertEquals(90.0, ColorConversions.convertCieLabToCieLch(50, 0, 10).h, 1e-12);
        assertEquals(180.0, ColorConversions.convertCieLabToCieLch(50, -10, 0).h, 1e-12);
        assertEquals(270.0, ColorConversions.convertCieLabToCieLch(50, 0, -10).h, 1e-12);
    }

    /**
     * Grigi (S = 0): il ramo acromatico di HSL/HSV. Il valore 0x808080 ha L = 128/255 > 0.5, 0x404040 ha L &lt; 0.5.
     */
    @Test
    void testAchromatic() {
        assertEquals(0xff808080, ColorConversions.convertHslToRgb(0, 0, 128 / 255.0));
        assertEquals(0xff404040, ColorConversions.convertHsvToRgb(0.3, 0, 64 / 255.0));
        final ColorHsl hsl = ColorConversions.convertRgbToHsl(0x404040);
        assertEquals(0.0, hsl.h, 0.0);
        assertEquals(0.0, hsl.s, 0.0);
        assertEquals(64 / 255.0, hsl.l, 1e-12);
        assertTrue(ColorConversions.convertRgbToHsv(0x404040).s == 0.0);
    }
}
