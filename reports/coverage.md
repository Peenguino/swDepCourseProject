# Lab4 - Code Coverage with JaCoCo

[![Codecov](https://codecov.io/gh/Peenguino/swDepCourseProject/branch/master/graph/badge.svg)](https://codecov.io/gh/Peenguino/swDepCourseProject)
![JaCoCo line library](https://img.shields.io/badge/JaCoCo%20line%20(library)-93.5%25-brightgreen)
![JaCoCo branch library](https://img.shields.io/badge/JaCoCo%20branch%20(library)-85.0%25-green)
![JaCoCo line backend](https://img.shields.io/badge/JaCoCo%20line%20(backend)-97.2%25-brightgreen)
![JaCoCo branch backend](https://img.shields.io/badge/JaCoCo%20branch%20(backend)-90.0%25-brightgreen)

- **Codecov updated** by **CI** on **every push**.
- **Static badges** based on **local** final run.

## Coverage Configuration

**JaCoCo 0.8.16** is configured in both [`pom.xml`](../pom.xml) (library) and [`backend/pom.xml`](../backend/pom.xml) with three executions:
1. `prepare-agent`, **before the tests** (`mvn test`): sets up the measurement, raw data saved in `target/jacoco.exec`.
2. `report`, **after the tests** (`mvn test` for the library, `mvn verify` for the backend): turns the raw data into HTML/XML/CSV reports in `target/site/jacoco/`.
    - CSV exports: [library](./exports/jacoco/library/jacoco.csv), [backend](./exports/jacoco/backend/jacoco.csv).
3. `check` (`mvn verify`): blocks the build if a package is below the **quality gates**:

| Counter | Minimum |
|---|---|
| `LINE` covered ratio | 0.80 |
| `BRANCH` covered ratio | 0.75 |
| `CLASS` covered ratio | 1.0 |

`mvn clean verify` fails if any package is below a gate.

### CI integration (Codecov)
- `ci.yml` runs `mvn install` (library) and `mvn verify` (backend), so **gates block every push**.
- `dorny/test-reporter` shows test results (passed/failed per class) in the run's Checks tab.
- `codecov-action` uploads:
    - each `jacoco.xml`, tagged `library`/`backend` to keep the two coverages separate on Codecov.
    - the Surefire XML, for Codecov's failed/slow test history.
- `codecov.yml`: Codecov statuses are **informational**, the blocking gate stays JaCoCo.
- Mutation testing runs in a separate, **manual** workflow ([mutation.md](./mutation.md)).

## Coverage Analysis

- **Baseline**: Apache suite + Lab 3 tests.
- **Final**: Lab 4 tests. 
    - **Exports**: [library](./exports/jacoco/library/jacoco.csv), [backend](./exports/jacoco/backend/jacoco.csv).

| | Baseline | Final |
|---|---|---|
| **Library line** | 79.3% | **93.5%** (15927/17032) |
| **Library branch** | 65.8% | **85.0%** (6079/7153) |
| **Library methods** | 81.6% | 95.4% |
| **Backend line** | 89.7% | **97.2%** (141/145) |
| **Backend branch** | 70.0% | **90.0%** (18/20) |
| Library classes with a covered method | 419/434 | 434/434 |
| Packages violating a gate | **29 / 43** | **0** |

**Methods not covered**: 117 of 2571 in the library (none in the backend), mostly in `tiff` (28), `png.chunks` (14) and `gif` (9):
- **Debug output**: `dumpImageFile` (TIFF, GIF, PNM), `dump`, GIF `toString`.
- **Rare accessors**: `TiffField.getDoubleArrayValue`/`getLongValue`, `TiffImageParser.collectRawImageData`.
- **Unreachable paths**: `T4AndT6Compression.lowerBound`, `BufferOutputStream.write(int)`.
- **Backend**: only the `IOException` branches of `ImageService`.

## Tests Added

- **Synthetic files** built byte by byte for branches no sample image triggers (PSD, JPEG, BMP, ICNS, PNG).
- **Write/read round trips** with every option (PCX, PNM, TIFF, ICO) and **error paths** (PNM, XBM, IPTC).
- **Value classes** never instantiated: `psd.dataparsers`, `tiff.taginfos`, `tiff.fieldtypes`, `webp.chunks`, `Debug`.
- **Backend**: `ImageControllerTest` (MockMvc), new `ImageServiceTest` cases, `main` test.