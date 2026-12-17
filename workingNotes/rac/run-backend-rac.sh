#!/usr/bin/env bash
# Lab 5 - OpenJML RAC on the JML-specified backend classes (ImageAsset, ImageService, ImageResponse, UpdateImageRequest).
# Run from the repository root:  workingNotes/rac/run-backend-rac.sh [--compile-only]
#
#   1. instrument the classes with openjml -rac        -> backend/target/jml-rac/backend
#   2. compile the driver (system javac, --release 21 to run on the JDK 21 of OpenJML) -> backend/target/jml-rac/driver-backend
#   3. run the driver with the instrumented classes FIRST on the classpath; no Spring context, no database
#      (in-memory repository, temporary storage folder backend/target/jml-rac/backend-storage)
#      -> workingNotes/rac/rac-backend.log (full output) + rac-backend-summary.txt (violations per scenario)
set -euo pipefail
# LOG_SUFFIX (e.g. -v2) keeps the logs of a previous run, as done for the ESC logs
SUFFIX="${LOG_SUFFIX:-}"

cd "$(git rev-parse --show-toplevel)"
OPENJML_HOME="${OPENJML_HOME:-$HOME/opt/openjml}"
OUT=workingNotes/rac
RAC_DIR=backend/target/jml-rac/backend
DRV_DIR=backend/target/jml-rac/driver-backend
STORAGE=backend/target/jml-rac/backend-storage
B=backend/src/main/java/it/course/imaging/image

[ -d backend/target/classes ] || mvn -q -o -f backend/pom.xml compile
# test scope included: the driver uses MockMultipartFile from spring-test
[ -f backend/target/cp.txt ] || mvn -q -f backend/pom.xml dependency:build-classpath -Dmdep.outputFile=target/cp.txt
BE_DEPS="$(cat backend/target/cp.txt)"

echo ">> openjml -rac ($("$OPENJML_HOME/openjml" --version 2>&1))"
rm -rf "$RAC_DIR" "$DRV_DIR" "$STORAGE"
mkdir -p "$RAC_DIR" "$DRV_DIR" "$STORAGE"   # the output folder must exist, otherwise OpenJML crashes
"$OPENJML_HOME/openjml" -rac -d "$RAC_DIR" -cp "$BE_DEPS" -sourcepath backend/src/main/java \
    $B/ImageAsset.java $B/ImageService.java $B/ImageResponse.java $B/UpdateImageRequest.java 2>&1 \
    | sed -e "s#$(pwd)/##g" -e "s#$OPENJML_HOME#\$OPENJML_HOME#g" | tee "$OUT/rac-backend-compile$SUFFIX.log"

echo ">> javac BackendRacDriver"
javac --release 21 -d "$DRV_DIR" -cp "backend/target/classes:$BE_DEPS" "$OUT/BackendRacDriver.java"

if [ "${1:-}" = "--compile-only" ]; then
    echo ">> compile only: $(find "$RAC_DIR" -name '*.class' | wc -l) instrumented classes, driver ready"
    exit 0
fi

echo ">> run (RAC reports every violation and keeps going)"
"$OPENJML_HOME/openjml-java" -ea -cp "$RAC_DIR:$DRV_DIR:backend/target/classes:$BE_DEPS" BackendRacDriver "$STORAGE" 2>&1 \
    | sed -e "s#$(pwd)/##g" -e "s#$OPENJML_HOME#\$OPENJML_HOME#g" | tee "$OUT/rac-backend$SUFFIX.log"

# Violations per scenario: "verify:" lines that are not just pointers to the associated declaration.
awk '
    /^=== \[/ { if (id != "") print id ": " n " violation(s)" (n ? "  " kinds : ""); id = $2; n = 0; kinds = ""; next }
    /^=== END/ { if (id != "") print id ": " n " violation(s)" (n ? "  " kinds : ""); id = ""; print; next }
    /verify: / && !/Associated declaration/ && !/Associated method exit/ {
        n++; sub(/.*verify: /, ""); kinds = kinds "[" $0 "] "
    }
    /Runtime exception while evaluating/ { n++; kinds = kinds "[UNDEFINED: " $0 "] " }
' "$OUT/rac-backend$SUFFIX.log" > "$OUT/rac-backend-summary$SUFFIX.txt"
echo ">> summary in $OUT/rac-backend-summary$SUFFIX.txt"
