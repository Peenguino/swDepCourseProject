#!/usr/bin/env bash
# Lab 5 - OpenJML RAC on the five JML-specified library classes.
# Run from the repository root:  workingNotes/rac/run-library-rac.sh [--compile-only]
#
#   1. instrument the classes with openjml -rac        -> target/jml-rac/library
#   2. compile the driver (system javac, --release 21 to run on the JDK 21 of OpenJML) -> target/jml-rac/driver-library
#   3. run the driver with the instrumented classes FIRST on the classpath
#      -> workingNotes/rac/rac-library.log (full output) + rac-library-summary.txt (violations per scenario)
set -euo pipefail

cd "$(git rev-parse --show-toplevel)"
OPENJML_HOME="${OPENJML_HOME:-$HOME/opt/openjml}"
OUT=workingNotes/rac
RAC_DIR=target/jml-rac/library
DRV_DIR=target/jml-rac/driver-library
L=src/main/java/org/apache/commons/imaging

[ -d target/classes ] || mvn -q -o compile
[ -f target/cp.txt ] || mvn -q dependency:build-classpath -Dmdep.outputFile=target/cp.txt
LIB_DEPS="$(cat target/cp.txt)"

echo ">> openjml -rac ($("$OPENJML_HOME/openjml" --version 2>&1))"
rm -rf "$RAC_DIR" "$DRV_DIR"
mkdir -p "$RAC_DIR" "$DRV_DIR"   # the output folder must exist, otherwise OpenJML crashes
# --spec-math=safe: with the default \bigint spec arithmetic OpenJML 21.0.29 RAC crashes on RationalNumber
"$OPENJML_HOME/openjml" -rac --spec-math=safe -d "$RAC_DIR" -cp "$LIB_DEPS" -sourcepath src/main/java \
    $L/common/RationalNumber.java $L/common/Allocator.java $L/palette/SimplePalette.java \
    $L/internal/SafeOperations.java $L/PixelDensity.java 2>&1 | tee "$OUT/rac-library-compile.log"

echo ">> javac LibraryRacDriver"
javac --release 21 -d "$DRV_DIR" -cp target/classes "$OUT/LibraryRacDriver.java"

if [ "${1:-}" = "--compile-only" ]; then
    echo ">> compile only: $(find "$RAC_DIR" -name '*.class' | wc -l) instrumented classes, driver ready"
    exit 0
fi

echo ">> run (RAC reports every violation and keeps going)"
"$OPENJML_HOME/openjml-java" -ea -cp "$RAC_DIR:$DRV_DIR:target/classes:$LIB_DEPS" LibraryRacDriver 2>&1 \
    | sed -e "s#$(pwd)/##g" -e "s#$OPENJML_HOME#\$OPENJML_HOME#g" | tee "$OUT/rac-library.log"

# Violations per scenario: "verify:" lines that are not just pointers to the associated declaration.
awk '
    /^=== \[/ { if (id != "") print id ": " n " violation(s)" (n ? "  " kinds : ""); id = $2; n = 0; kinds = ""; next }
    /^=== END/ { if (id != "") print id ": " n " violation(s)" (n ? "  " kinds : ""); id = ""; print; next }
    /verify: / && !/Associated declaration/ && !/Associated method exit/ {
        n++; sub(/.*verify: /, ""); kinds = kinds "[" $0 "] "
    }
    /Runtime exception while evaluating/ { n++; kinds = kinds "[UNDEFINED: " $0 "] " }
' "$OUT/rac-library.log" > "$OUT/rac-library-summary.txt"
echo ">> summary in $OUT/rac-library-summary.txt"
