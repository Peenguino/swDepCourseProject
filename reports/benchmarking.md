# Lab 6 - Microbenchmarking (JMH)

## Methods and why them
All benchmarks follow the backend's "convert to PNG" path, `ImageService.convertToPng` -> `PngWriter.writeImage`.

| ID | Method | Why |
|---|---|---|
| B1 | `Imaging.writeImageToBytes(.., PNG)` | Main hot path. Output was built one byte at a time (H1) and CRC used a hand-made table (H3) |
| B2 | `PaletteFactory.hasTransparency` / `isGrayscale` | Full pixel scan on every PNG write, one `getRGB` per pixel (H2) |
| B3 | `PngCrc` vs JDK `CRC32` | Custom CRC rebuilt its table per instance (H3); `CRC32` is the control |
| B4 | `ImageService.convertToPng` (backend) | Do library gains reach the application? |

Inputs: seeded photo-like images (RGB, opaque ARGB, gray) at 256/1024 px, CRC buffers from 1 KiB to 1 MiB.

## Configuration
- JMH 1.37, `AverageTime`, `@Warmup(5 x 1 s)`, `@Measurement(5 x 1 s)`, `@Fork(3)`.
- Run with `mvn -Pbenchmark` on an isolated copy (no IDE compiler). JDK 27, Ryzen 5 5500U, same power state for every session.
- **AMBER** (S3): `-hmodel oscnn`, 100 ms iterations, halts once the AI model judges the last 100 iterations steady.
- **JU2JMH** (S5): 3 unit tests converted, same fixed configuration.

## Benchmarking Sessions
| Session | Code | Warm-up |
|---|---|---|
| S1 | original baseline | fixed |
| S2 | H1+H2+H3 | fixed |
| S3 | H1+H2+H3 | AMBER |
| S5 | JU2JMH benchmarks on S1 and S2 code | fixed |

## Hypotesis (H) Used
- **H1** `PngWriter`: preallocated `byte[]` instead of byte-by-byte `ByteArrayOutputStream.write`. 
  - **Kept.**
- **H2** `PaletteFactory`: one bulk `getRGB` per row. 
  - **Reverted**: slower (see results).
- **H3** `PngWriter` uses JDK `CRC32`, and the `PngCrc` table is now static. 
  - **Kept.**

Output is byte-identical to before (SHA-256 on 9 writer paths); all tests pass.

## Results (S1 -> S2)
| Benchmark | S1 | S2 | Δ |
|---|---|---|---|
| B1 RGB 1024 | 112.4 ms | 102.4 ms | -8.9% |
| B1 ARGB 1024 | 114.6 ms | 105.1 ms | -8.3% |
| B1 GRAY 1024 | 37.7 ms | 34.7 ms | -7.9% |
| B2 hasTransparency 1024 | 1944 µs | 2721 µs | **+40%** |
| B2 isGrayscale 1024 | 1904 µs | 2858 µs | **+50%** |
| B3 PngCrc 1 KiB | 3.10 µs | 2.05 µs | -34% |
| B3 PngCrc vs CRC32, 1 MiB | 2093 µs | 66 µs | 32x |
| B4 convertToPng 1024 | 123.8 ms | 112.9 ms | -8.8% |

The 256 px cases behave the same way (B1 -7.6% to -9.5%, B4 -10.4%).

## Analysis
- **H1 and H3 confirmed.** About 5.4 ms of the 10 ms gain on B1 comes from the CRC and about 4.6 ms from the buffer. ~90% of the remaining time is `Deflater`.
- **H2 refuted.** Bulk `getRGB` still converts the color per pixel and adds an array copy. The per-pixel version, inlined by the JIT, is faster. The change was reverted, so B2 of the final code equals S1.
- **The backend benefits.** B4 gains about as much as B1 (-10.9 ms), so the library gain reaches the application.
- **AMBER (S3).** All 54 forks halted at the earliest point (~101 iterations), and every score is within ±3% of S2. The fixed 5 x 1 s warm-up was already enough, and AMBER saved no time (+5-13%).
- **JU2JMH (S5).** Only `--ju-runner-benchmark` converted the package-private JUnit 5 tests, it runs each test through the JUnit launcher (~0.35 ms per call).

| Converted test | Δ S1->S2 | Hand-written |
|---|---|---|
| `testWriteWithPredictor` (12 ms) | -8.7% | B1 ✓ |
| `testHasTransparency` / `testIsGrayscale` | +5% / 0% (noise) | B2: H2 regression missed |
| `testCrc` | -5% (noise) | B3: -34% missed |

  Only tests that do over 1 ms of work produce useful benchmarks. The small ones measure the launcher and had not reached steady state.

## Key findings
1. PNG writing is 8-10% faster (H1+H3), in the library and in the backend.
2. The second hypotesis (H2) was a 40-50% regression so it was caught and reverted.
3. The fixed warm-up was enough and AMBER confirmed it but did not shorten runs.
4. Auto-generated benchmarks found the large gain but missed the regression.

## Benchmark files
- **Benchmarks**: `src/test/java/.../benchmarks/` (B1, B2, inputs), `formats/png/PngCrcBenchmark.java` (B3), `backend/.../benchmarks/ConvertToPngBenchmark.java` (B4)
- **JU2JMH**: `*_JU5Benchmark.java` in `formats/png/` and `palette/`
- **Results (JSON + logs)**: [`workingNotes/benchmarking/`](../workingNotes/benchmarking/) `S1/`, `S2/`, `S3/`, `S5/`