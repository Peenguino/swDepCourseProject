# Lab4 - Mutation Testing with PITest

![Mutation library](https://img.shields.io/badge/PITest%20mutation%20(library)-88%25-brightgreen)
![Mutation backend](https://img.shields.io/badge/PITest%20mutation%20(backend)-100%25-brightgreen)

Static badges: **local** final run.

Mutation testing was run with **PITest 1.30.2** (`pitest-junit5-plugin` 1.2.3) on **both projects**, to measure whether the tests written for the JaCoCo gates actually **check** the behaviour they execute.

## Configuration

The plugin is **not bound** to the Maven lifecycle (`mvn org.pitest:pitest-maven:mutationCoverage`).
- A library run takes ~15 min, too costly for every push: in CI it runs only in [`mutation.yml`](../.github/workflows/mutation.yml), **manual trigger** with gates active.

| | Library | Backend |
|---|---|---|
| Target classes | `common`, `mylzw`, `color`, `palette` | `it.course.imaging.*` |
| Target tests | **whole suite** | whole suite |
| Mutators | `CONDITIONALS_BOUNDARY`, `NEGATE_CONDITIONALS`, `MATH`, `INCREMENTS`, `PRIMITIVE_RETURNS` | `NEGATE_CONDITIONALS`, `CONDITIONALS_BOUNDARY`, `EMPTY_RETURNS`, `NULL_RETURNS`, `VOID_METHOD_CALLS` |

- **Library scope**: four algorithmic packages (bit packing, byte order, color math, quantization), where wrong shifts and wrong operators are the realistic faults.
- **Backend**: validation, repository, response logic, so mutators target returned values and side-effect calls.
- **Whole suite as target tests**: restricting tests to the four packages gave 74% coverage and 55% score, because much of `common` is exercised by format tests.
- **Quality gates**: the build fails if the mutation score or the line coverage of mutated classes is below 80%. 
    - Both thresholds are Maven properties, set to 0 from the command line (`-Dpitest.mutationThreshold=0`) only for the baseline run, the **final run** passed with the **gates active**.
- **Outputs**: HTML and XML, `8` threads, `-Xmx1g` for the forked JVMs (two `MEMORY_ERROR`s otherwise).

## Mutation Analysis

| | Baseline | Final | Exports |
|---|---|---|---|
| **Library** | 1754 / 2451 killed, **72%** | 2058 / 2372, **88%** | [narrow](./exports/pitest/library/baseline-narrow/summary.csv), [baseline](./exports/pitest/library/baseline/summary.csv), [after color](./exports/pitest/library/after-color/summary.csv), [final](./exports/pitest/library/final/summary.csv) |
| `color` | 58% | 91% | |
| `common` | 77% | 87% | |
| `mylzw` | 82% | 96% | |
| `palette` | 78% | 84% | |
| **Backend** | 43 / 45, **96%** | 45 / 45, **100%** | [baseline](./exports/pitest/backend/baseline/summary.csv), [final](./exports/pitest/backend/final/summary.csv) |

Each export folder also holds `mutations.xml` (every mutant), the console log and the zipped HTML report.

**Survived mutation patterns** found in the baseline:
- **Self-referencing oracles**: `convertCieLabToArgbTest` was checked against itself in TIFF/PSD tests.
- **Weak round-trips**: RGB to X to RGB rounds to 0..255 and hides errors.
- **`hashCode`** checked only on identical copies, so a constant hash passed.
- **Byte order** tested only by round-trip, where the same shift error in write and read cancels out.
- **Indirect coverage only**: `mylzw` had no direct test, octal escapes of `BasicCParser` were never executed.

## Tests Added

Expected values come from **independent oracles**, not from the code under test:
- **color**: `ColorConversionsOracleTest` against standard sRGB/CIE/DIN99 formulas ([color_oracle.py](../workingNotes/mutation/color_oracle.py)), `ColorHashCodeContractTest`.
- **common**: hand-computed byte layouts at non-zero offsets, PackBits against the Apple TN1023 example, `RationalNumber` exactly on `Integer.MAX_VALUE`/`MIN_VALUE`, `ImageBuilder` sub-images touching the border, C escapes.
- **mylzw**: MSB-first (TIFF/PSD) and LSB-first (GIF) 9-bit codes.
- **palette**: Floyd-Steinberg compared pixel by pixel with [dithering_oracle.py](../workingNotes/mutation/dithering_oracle.py).
- **backend**: `list()` and `get()` of `ImageController`.

**Defects found**:
- **Fixed**: `convertCieLabToCieLch` returned hue **360** instead of 0 for b* = 0, a* > 0.
- **Documented**: `PackBits.decompress` throws on header -128, a no-op by specification.
- **Documented**: `MyBitOutputStream.getBytesWritten()` misses the flushed byte (unused in production).

## Remaining Survivors

The 275 mutants not killed were classified with [classify_survivors.py](../workingNotes/mutation/classify_survivors.py) ([result](./exports/pitest/library/final/survivors-classification.txt)):
- **27% equivalent** (cannot be killed, the behaviour does not change): `x >> 0` vs `x << 0`, `offset + 0` vs `- 0`, division by `kE = 1.0`, `+` vs `-` inside `hashCode`.
- **35% boundary** (`<` vs `<=`), mostly equivalent: in clamps and minimums both branches assign the same value.
- **32% real gaps**: code executed but not checked.
- **6% no coverage**: lines no test executes.
