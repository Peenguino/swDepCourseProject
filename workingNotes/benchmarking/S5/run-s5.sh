#!/bin/bash
# S5: benchmark generati da JU2JMH, eseguiti sul codice S1 (b59fbc55) e S2 (d0b82c97), config fissa (5x1s, 5x1s, 3 fork).
# Test e benchmark = working tree attuale; cambia solo src/main dei 3 file toccati dai fix.
REPO=$1; BASE=$2; LOGS=$3
FILES="src/main/java/org/apache/commons/imaging/formats/png/PngWriter.java src/main/java/org/apache/commons/imaging/formats/png/PngCrc.java src/main/java/org/apache/commons/imaging/palette/PaletteFactory.java"
power() { echo "power_online=$(cat /sys/class/power_supply/A*/online) battery=$(cat /sys/class/power_supply/BAT*/capacity)% governor=$(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_governor)"; }
mkdir -p $LOGS; : > $LOGS/run-info.txt
echo "$(java -version 2>&1 | head -1)" >> $LOGS/run-info.txt
for v in S1:b59fbc55 S2:d0b82c97; do
  name=${v%%:*}; commit=${v##*:}; B=$BASE/bench-s5-$name
  rm -rf $B; mkdir -p $B
  rsync -a --exclude target --exclude .git --exclude workingNotes --exclude frontend $REPO/ $B/
  for f in $FILES; do git -C $REPO show $commit:$f > $B/$f; done
  (cd $B && sha256sum $FILES) > $LOGS/code-$name.sha256
  echo "$(date -Iseconds) $name (src/main da $commit) start $(power)" >> $LOGS/run-info.txt
  (cd $B && mvn -Pbenchmark clean test -Dbenchmark=_JU5Benchmark > $LOGS/$name.log 2>&1); echo "$name exit=$? $(date -Iseconds) $(power)" >> $LOGS/run-info.txt
  cp $B/target/jmh-result._JU5Benchmark.json $LOGS/$name.json
done
