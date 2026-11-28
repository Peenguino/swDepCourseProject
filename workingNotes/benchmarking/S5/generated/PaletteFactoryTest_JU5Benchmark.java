package org.apache.commons.imaging.palette;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectMethod;

@State(Scope.Thread)
public class PaletteFactoryTest_JU5Benchmark {

    private final Launcher launcher = LauncherFactory.create();

    private void runBenchmark(String className, String methodName) {
        LauncherDiscoveryRequest request = LauncherDiscoveryRequestBuilder.request().selectors(selectMethod(className, methodName)).build();
        this.launcher.execute(request);
    }

    @Benchmark
    public void benchmark_testCountTransparentColors() {
        this.runBenchmark("org.apache.commons.imaging.palette.PaletteFactoryTest", "testCountTransparentColors");
    }

    @Benchmark
    public void benchmark_testHasTransparency() {
        this.runBenchmark("org.apache.commons.imaging.palette.PaletteFactoryTest", "testHasTransparency");
    }

    @Benchmark
    public void benchmark_testIsGrayscale() {
        this.runBenchmark("org.apache.commons.imaging.palette.PaletteFactoryTest", "testIsGrayscale");
    }

    @Benchmark
    public void benchmark_testMakeExactRgbPaletteFancy() {
        this.runBenchmark("org.apache.commons.imaging.palette.PaletteFactoryTest", "testMakeExactRgbPaletteFancy");
    }

    @Benchmark
    public void benchmark_testMakeExactRgbPaletteSimple() {
        this.runBenchmark("org.apache.commons.imaging.palette.PaletteFactoryTest", "testMakeExactRgbPaletteSimple");
    }

    @Benchmark
    public void benchmark_testMakeQuantizedRgbaPalette() {
        this.runBenchmark("org.apache.commons.imaging.palette.PaletteFactoryTest", "testMakeQuantizedRgbaPalette");
    }

    @Benchmark
    public void benchmark_testMakeQuantizedRgbPalette() {
        this.runBenchmark("org.apache.commons.imaging.palette.PaletteFactoryTest", "testMakeQuantizedRgbPalette");
    }
}
