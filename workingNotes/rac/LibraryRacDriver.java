import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;

import org.apache.commons.imaging.PixelDensity;
import org.apache.commons.imaging.common.Allocator;
import org.apache.commons.imaging.common.RationalNumber;
import org.apache.commons.imaging.internal.SafeOperations;
import org.apache.commons.imaging.palette.SimplePalette;

/**
 * RAC driver for the five JML-specified library classes (Lab 5).
 *
 * Each scenario runs in isolation: OpenJML RAC (default options) prints every JML violation on
 * stdout and keeps going, and Java exceptions are caught here, so a single run collects all the
 * violations. Every scenario header states what is expected, so the log can be read against it:
 *   OK           no JML violation expected;
 *   CALLER       the driver deliberately breaks a precondition (RAC must blame the call site);
 *   B / L / S    an ESC finding (code defect / tool limit / spec error) checked at runtime.
 */
public final class LibraryRacDriver {

    @FunctionalInterface
    private interface Body {
        Object run() throws Throwable;
    }

    private static int scenarios;
    private static int javaExceptions;

    private static void scenario(final String id, final String call, final String expected, final Body body) {
        scenarios++;
        System.out.println();
        System.out.println("=== [" + id + "] " + call);
        System.out.println("    expected: " + expected);
        System.out.flush();
        try {
            final Object result = body.run();
            System.out.println("    -> result: " + describe(result));
        } catch (Throwable t) {
            if (t instanceof InvocationTargetException && t.getCause() != null) {
                t = t.getCause(); // reflective call (package-private method)
            }
            javaExceptions++;
            System.out.println("    -> Java exception: " + t);
        }
        System.out.flush();
    }

    private static String describe(final Object o) {
        if (o instanceof RationalNumber) {
            final RationalNumber r = (RationalNumber) o;
            return r.numerator + "/" + r.divisor + (r.unsignedType ? " (unsigned)" : " (signed)");
        }
        if (o instanceof int[]) {
            return "int[" + ((int[]) o).length + "]";
        }
        if (o instanceof byte[]) {
            return "byte[" + ((byte[]) o).length + "]";
        }
        if (o instanceof PixelDensity) {
            final PixelDensity p = (PixelDensity) o;
            return "PixelDensity(h=" + p.getRawHorizontalDensity() + ", v=" + p.getRawVerticalDensity() + ")";
        }
        return String.valueOf(o);
    }

    private static Object factoryMethod(final long n, final long d) throws Exception {
        final Method m = RationalNumber.class.getDeclaredMethod("factoryMethod", long.class, long.class);
        m.setAccessible(true);
        return m.invoke(null, n, d);
    }

    public static void main(final String[] args) {
        System.out.println("LibraryRacDriver - OpenJML RAC, Lab 5");
        rationalNumber();
        allocator();
        safeOperations();
        simplePalette();
        pixelDensity();
        System.out.println();
        System.out.println("=== END: " + scenarios + " scenarios, " + javaExceptions + " ended with a Java exception");
    }

    // ------------------------------------------------------------------ RationalNumber

    private static void rationalNumber() {
        scenario("RN-01", "new RationalNumber(3, 4): doubleValue/intValue/longValue", "OK",
                () -> {
                    final RationalNumber r = new RationalNumber(3, 4);
                    return r.doubleValue() + " / " + r.intValue() + " / " + r.longValue();
                });
        scenario("RN-02", "new RationalNumber(-1, 2, true): unsigned wrap, intValue narrowing",
                "OK (numerator 0xFFFFFFFF; intValue wraps around as declared by code_java_math)",
                () -> {
                    final RationalNumber r = new RationalNumber(-1, 2, true);
                    return describe(r) + ", intValue=" + r.intValue() + ", longValue=" + r.longValue();
                });
        scenario("RN-03", "new RationalNumber(1, 0)",
                "CALLER: precondition divisor != 0 is false (invariant divisor != 0 broken as a consequence)",
                () -> new RationalNumber(1, 0));
        scenario("RN-04", "new RationalNumber(3, 4).negate()", "OK", () -> new RationalNumber(3, 4).negate());
        scenario("RN-05", "new RationalNumber(Integer.MIN_VALUE, 1).negate()",
                "B (hypothesis 1): -MIN_VALUE = 2^31 is out of the signed range -> precondition of the private constructor, invariant, postcondition",
                () -> new RationalNumber(Integer.MIN_VALUE, 1).negate());
        scenario("RN-06", "new RationalNumber(1, Integer.MIN_VALUE, true).negate()",
                "B (hypothesis 2): unsigned divisor 2^31 is kept in a signed result -> invariant / private constructor precondition",
                () -> new RationalNumber(1, Integer.MIN_VALUE, true).negate());
        scenario("RN-07", "new RationalNumber(Integer.MIN_VALUE, 2, true).negate()",
                "OK (high bit set but reducible by gcd 2: third spec case)",
                () -> new RationalNumber(Integer.MIN_VALUE, 2, true).negate());
        scenario("RN-08", "new RationalNumber(-1, 1, true).negate()",
                "OK: NumberFormatException allowed by signals_only (ESC ExceptionList left unexplained: L to confirm)",
                () -> new RationalNumber(-1, 1, true).negate());
        scenario("RN-09", "factoryMethod(6, 4)", "OK (3/2)", () -> factoryMethod(6, 4));
        scenario("RN-10", "factoryMethod(Integer.MIN_VALUE, -1)",
                "B (hypothesis 3): n / gcd = 2^31, the (int) cast wraps to MIN_VALUE -> postcondition 'same value'",
                () -> factoryMethod(Integer.MIN_VALUE, -1));
        scenario("RN-11", "factoryMethod(1L << 40, 3)",
                "CALLER (by design): truncation path deliberately unspecified -> precondition false",
                () -> factoryMethod(1L << 40, 3));
        scenario("RN-12", "valueOf(0.75)", "OK", () -> RationalNumber.valueOf(0.75));
        scenario("RN-13", "valueOf(-2.5)", "OK (negative path goes through negate)", () -> RationalNumber.valueOf(-2.5));
        scenario("RN-14", "valueOf(0) / valueOf(1e10) / valueOf(-1e10)", "OK (the three exact postconditions)",
                () -> describe(RationalNumber.valueOf(0)) + " | " + describe(RationalNumber.valueOf(1e10)) + " | "
                        + describe(RationalNumber.valueOf(-1e10)));
        scenario("RN-15", "valueOf(Double.NaN)",
                "B (hypothesis 4): builds new RationalNumber(1, 0) -> precondition divisor != 0 / invariant",
                () -> RationalNumber.valueOf(Double.NaN));
        scenario("RN-16", "valueOf(1e-12)",
                "B (hypothesis 4): approx + 1 overflows -> negative divisor; no clause may catch it (spec too weak?)",
                () -> RationalNumber.valueOf(1e-12));
    }

    // ------------------------------------------------------------------ Allocator

    private static void allocator() {
        scenario("AL-01", "check(100) / checkByteArray(100)", "OK",
                () -> Allocator.check(100) + " / " + Allocator.checkByteArray(100));
        scenario("AL-02", "byteArray(10) / byteArray(10L) / intArray(10)", "OK (\\fresh skipped by RAC)",
                () -> describe(Allocator.byteArray(10)) + " / " + describe(Allocator.byteArray(10L)) + " / "
                        + describe(Allocator.intArray(10)));
        scenario("AL-03", "check(1_073_741_825)  (LIMIT + 1)", "OK: AllocationRequestException (exceptional_behavior)",
                () -> Allocator.check(1_073_741_825));
        scenario("AL-04", "check(-5)", "OK by spec: negative requests are accepted (root of the B on xxxArray)",
                () -> Allocator.check(-5));
        scenario("AL-05", "check(Integer.MAX_VALUE, 8)",
                "L (ESC, Math.multiplyExact unspecified): overflow -> AllocationRequestException, no violation expected",
                () -> Allocator.check(Integer.MAX_VALUE, 8));
        scenario("AL-06", "check(300_000_000, 4)", "OK: product 1.2e9 > LIMIT -> AllocationRequestException",
                () -> Allocator.check(300_000_000, 4));
        scenario("AL-07", "check(-1, 4)", "OK by spec (-4 is within [MIN_VALUE, LIMIT])", () -> Allocator.check(-1, 4));
        scenario("AL-08", "check(10L, 4) / check(1L << 40, 1)",
                "L (ESC, Math.toIntExact unspecified): first OK, second AllocationRequestException",
                () -> {
                    final String first = String.valueOf(Allocator.check(10L, 4));
                    try {
                        return first + " / " + Allocator.check(1L << 40, 1);
                    } catch (final RuntimeException e) {
                        return first + " / " + e;
                    }
                });
        scenario("AL-09", "byteArray(-1)",
                "CALLER: precondition 0 <= request is false, then NegativeArraySizeException",
                () -> Allocator.byteArray(-1));
        scenario("AL-10", "byteArray(1L << 33) / intArray(268_435_457)",
                "OK: both exceed LIMIT -> AllocationRequestException before allocating",
                () -> {
                    String s;
                    try {
                        s = describe(Allocator.byteArray(1L << 33));
                    } catch (final RuntimeException e) {
                        s = e.toString();
                    }
                    try {
                        return s + " / " + describe(Allocator.intArray(268_435_457));
                    } catch (final RuntimeException e) {
                        return s + " / " + e;
                    }
                });
        final String[] names = {"charArray", "shortArray", "longArray", "floatArray", "doubleArray"};
        for (int i = 0; i < names.length; i++) {
            final String name = names[i];
            scenario("AL-" + (11 + i), name + "(-1)",
                    "B (ESC PossiblyNegativeSize): unspecified method, NegativeArraySizeException not in the Javadoc",
                    () -> {
                        switch (name) {
                            case "charArray": return Allocator.charArray(-1).length;
                            case "shortArray": return Allocator.shortArray(-1).length;
                            case "longArray": return Allocator.longArray(-1).length;
                            case "floatArray": return Allocator.floatArray(-1).length;
                            default: return Allocator.doubleArray(-1).length;
                        }
                    });
        }
    }

    // ------------------------------------------------------------------ SafeOperations

    private static void safeOperations() {
        scenario("SO-01", "add(1, 2, 3)", "OK (sum = 6)", () -> SafeOperations.add(1, 2, 3));
        scenario("SO-02", "add(Integer.MAX_VALUE, -1)", "OK", () -> SafeOperations.add(Integer.MAX_VALUE, -1));
        scenario("SO-03", "add(Integer.MAX_VALUE, 1)",
                "OK by our spec (ArithmeticException); L: IntStream.jml does not declare it",
                () -> SafeOperations.add(Integer.MAX_VALUE, 1));
        scenario("SO-04", "add(Integer.MAX_VALUE, 1, -1)",
                "ArithmeticException although the total fits: partial sum overflows (why the spec quantifies over prefixes)",
                () -> SafeOperations.add(Integer.MAX_VALUE, 1, -1));
        scenario("SO-05", "add(Integer.MIN_VALUE, -1)", "as SO-03 (negative overflow)",
                () -> SafeOperations.add(Integer.MIN_VALUE, -1));
        scenario("SO-06", "add(5)", "OK: IllegalArgumentException (exceptional_behavior)", () -> SafeOperations.add(5));
        scenario("SO-07", "add((int[]) null)", "OK: IllegalArgumentException (nullable parameter)",
                () -> SafeOperations.add((int[]) null));
    }

    // ------------------------------------------------------------------ SimplePalette

    private static void simplePalette() {
        scenario("SP-01", "new SimplePalette({10, 20, 30, 20}): length, getEntry(1), getPaletteIndex(20), getPaletteIndex(99)",
                "OK (index of the FIRST occurrence = 1, missing colour = -1; loop invariant checked at runtime)",
                () -> {
                    final SimplePalette p = new SimplePalette(new int[] {10, 20, 30, 20});
                    return p.length() + ", " + p.getEntry(1) + ", " + p.getPaletteIndex(20) + ", " + p.getPaletteIndex(99);
                });
        scenario("SP-02", "defensive copy: change the caller's array after construction", "OK (getEntry(0) still 10)",
                () -> {
                    final int[] colours = {10, 20};
                    final SimplePalette p = new SimplePalette(colours);
                    colours[0] = 99;
                    return "getEntry(0) = " + p.getEntry(0) + ", caller array = " + Arrays.toString(colours);
                });
        scenario("SP-03", "new SimplePalette({})", "OK (empty palette: length 0, getPaletteIndex = -1)",
                () -> {
                    final SimplePalette p = new SimplePalette(new int[0]);
                    return p.length() + ", " + p.getPaletteIndex(0);
                });
        scenario("SP-04", "new SimplePalette(null)",
                "L (ESC ExceptionList, Objects.requireNonNull spec): NullPointerException, no violation expected",
                () -> new SimplePalette(null));
        scenario("SP-05", "getEntry(-1)", "CALLER: Palette precondition 0 <= index, then ArrayIndexOutOfBoundsException",
                () -> new SimplePalette(new int[] {1, 2, 3, 4}).getEntry(-1));
        scenario("SP-06", "getEntry(4) on a 4-entry palette", "CALLER: precondition index < length()",
                () -> new SimplePalette(new int[] {1, 2, 3, 4}).getEntry(4));
    }

    // ------------------------------------------------------------------ PixelDensity

    private static void pixelDensity() {
        scenario("PD-01", "createFromPixelsPerInch(300, 150): the six conversions", "OK",
                () -> conversions(PixelDensity.createFromPixelsPerInch(300, 150)));
        scenario("PD-02", "createFromPixelsPerCentimetre(100, 50): the six conversions", "OK",
                () -> conversions(PixelDensity.createFromPixelsPerCentimetre(100, 50)));
        scenario("PD-03", "createFromPixelsPerMetre(10000, 5000): the six conversions", "OK",
                () -> conversions(PixelDensity.createFromPixelsPerMetre(10000, 5000)));
        scenario("PD-04", "createUnitless(1, 1): raw getters and isUnitless", "OK",
                () -> {
                    final PixelDensity p = PixelDensity.createUnitless(1, 1);
                    return p.getRawHorizontalDensity() + ", " + p.getRawVerticalDensity() + ", unitless=" + p.isUnitless();
                });
        scenario("PD-05", "createUnitless(1, 1).horizontalDensityInches()",
                "CALLER: precondition !isUnitless(); the code divides by unitLength == 0 (result Infinity)",
                () -> PixelDensity.createUnitless(1, 1).horizontalDensityInches());
        scenario("PD-06", "createUnitless(0, 0).verticalDensityMetres()",
                "CALLER: precondition !isUnitless(); 0/0 = NaN would also break ensures \\result >= 0",
                () -> PixelDensity.createUnitless(0, 0).verticalDensityMetres());
        scenario("PD-07", "createFromPixelsPerInch(-1, 72)",
                "CALLER: precondition x >= 0 -> invariant horizontalDensity >= 0 broken on the result",
                () -> PixelDensity.createFromPixelsPerInch(-1, 72));
        scenario("PD-08", "createFromPixelsPerMetre(Double.NaN, 72)",
                "CALLER: NaN >= 0 is false -> precondition and invariant",
                () -> PixelDensity.createFromPixelsPerMetre(Double.NaN, 72));
    }

    private static String conversions(final PixelDensity p) {
        return "cm " + p.horizontalDensityCentimetres() + "/" + p.verticalDensityCentimetres()
                + ", in " + p.horizontalDensityInches() + "/" + p.verticalDensityInches()
                + ", m " + p.horizontalDensityMetres() + "/" + p.verticalDensityMetres();
    }

    private LibraryRacDriver() {
    }
}
