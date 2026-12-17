# Lab 5 - Formal Verification with JML

7 classes specified in JML, checked with **OpenJML 21.0.29**: ESC (static) and RAC (runtime).

## Verification Setup

| Mode | Command | Notes |
|---|---|---|
| Check | `openjml -check` | clean |
| ESC | `openjml -esc` | one class per run |
| RAC | `openjml -rac --spec-math=safe` | drivers: [library](../workingNotes/rac/LibraryRacDriver.java), [backend](../workingNotes/rac/BackendRacDriver.java) |

Findings: 
- **S** spec error (fixed) 
- **B** code defect (documented, not fixed) 
- **L** tool/JDK-spec limit.

## Specifications Added

| Class | Main specs |
|---|---|
| `RationalNumber` | 3 invariants, `factoryMethod`, `gcd` (`measured_by`), `negate` (3 cases) |
| `Allocator` | `check*`, `*Array`: normal + exceptional behavior |
| `SimplePalette` | invariant, defensive copy, loop invariant + `decreases` |
| `SafeOperations` | `add`: `\sum` over `\bigint`, no partial-sum overflow |
| `PixelDensity` | RAC only: 2 invariants, `!isUnitless()` on conversions |
| `ImageAsset` | 8 invariants = DB column constraints |
| `ImageService` | `behavior` + `signals_only`, model methods, RAC-only clauses |

## ESC Results

| Class | Valid/invalid | Findings | Logs |
|---|---|---|---|
| SimplePalette | 7/2 → 8/1 | S `Palette.getEntry` contract · L `requireNonNull` | [1](./exports/jml-logs/esc-SimplePalette.log) [2](./exports/jml-logs/esc-SimplePalette-v2.log) |
| Allocator | 17/8 → 18/7 | S exception ctors `pure` · B 5 `*Array` accept size < 0 · L `Math.*Exact` | [1](./exports/jml-logs/esc-Allocator.log) [2](./exports/jml-logs/esc-Allocator-v2.log) |
| RationalNumber | 7/8 → 8/7 | S invariant as `requires` · B `negate`, `factoryMethod` overflow · L `Number` spec | [1](./exports/jml-logs/esc-RationalNumber.log) [2](./exports/jml-logs/esc-RationalNumber-v2.log) |
| SafeOperations | 1/1 | L `reduce` not linked to `\sum` | [before](./exports/jml-logs/esc-SafeOperations.log) [final](./exports/jml-logs/esc-SafeOperations-v3.log) |
| ImageAsset | 15/3 | B JPA ctor leaves fields `null` · L `Instant.now()` | [1](./exports/jml-logs/esc-ImageAsset.log) |
| ImageService | 19/11 | S nullable timestamps, `UUID.equals` → RAC · L Spring calls | [1](./exports/jml-logs/esc-ImageService.log) |

## RAC Results

RAC crashed on 4 classes (method references, `>>=`, `\fresh`, `\sum` over `\bigint`): 
- fixed with equivalent, commented code. 
- `SafeOperations` keeps a `\bigint` contract for ESC and a `long` one for RAC (a `long`-only one breaks ESC, [v2](./exports/jml-logs/esc-SafeOperations-v2.log): 16 failures).

Each driver is a small program that calls the specified methods with chosen inputs (valid, invalid, edge cases) while RAC checks the contracts. Each call is a *test case*.

| Run | Test cases | No violation | With violations | Logs |
|---|---|---|---|---|
| Library | 52 | 34 | 18 | [log](./exports/jml-logs/rac-library.log), [summary](./exports/jml-logs/rac-library-summary.txt) |
| Backend 1 | 38 | 18 | 20 | [log](./exports/jml-logs/rac-backend.log), [summary](./exports/jml-logs/rac-backend-summary.txt) |
| Backend 2 | 39 | 27 | 12 | [log](./exports/jml-logs/rac-backend-v2.log), [summary](./exports/jml-logs/rac-backend-summary-v2.txt) |

**Backend 2**: re-run after fixing the `description` spec (below) and a driver bug.

| What was checked | What happened | Type |
|---|---|---|
| `RationalNumber.negate`/`factoryMethod` with `Integer.MIN_VALUE` | wrong result, as ESC predicted | B |
| `RationalNumber.factoryMethod` with a value beyond `int` | returns `0/1` (missed by ESC) | B |
| `RationalNumber.valueOf(NaN)` | builds a fraction with divisor 0 | B |
| `Allocator.*Array(-1)` | `NegativeArraySizeException`, as ESC predicted | B |
| `ImageService.update` with `null` description | spec forbade it, the API allows it: fixed | S |
| Too long/blank title given to the service | accepted: only the controller checks it | B |
| Cases ESC could not prove | behave as specified | ESC was L |
| JDK methods that throw (`IntStream.reduce`) | their JDK specs declare no exception | L |
| JPA no-arg ctor | `null` fields not reported (ESC found them) | RAC limit |

## Verification Success

- **Verified (ESC or RAC)**: `SimplePalette`, `Allocator.check*`, `PixelDensity`, `ImageService` (with the fixes).
- **Not verified (B)**: `RationalNumber.negate`/`factoryMethod`/`valueOf`, 5 `Allocator.*Array`, `ImageAsset` JPA constructor and title length.
- **Unprovable (L)**: unspecified/incomplete JDK and Spring specs, 2 ESC timeouts.

## Conclusions

- **ESC and RAC are complementary**: ESC found the `null` JPA fields (RAC: "undefined"); RAC found the `description` S and the `factoryMethod` bug.
- **Many ESC warnings are L** (incomplete JDK specs): RAC shows correct behavior.
- **Tool maturity**: RAC crashes, `nullable` ignored on annotated record components.
- **Contracts expose layering**: controller-only checks leave the service unprotected.
