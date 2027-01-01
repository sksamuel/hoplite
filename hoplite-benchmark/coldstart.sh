#!/usr/bin/env bash
# Launches N fresh JVMs loading BenchConfig and reports median cold / warm load time.
# usage: coldstart.sh [runs=15] [extra JVM args...]
set -euo pipefail
cd "$(dirname "$0")/.."
RUNS=${1:-15}; shift || true
CP=$(./gradlew -q :hoplite-benchmark:printClasspath | sed -n 's/^CP=//p')
for i in $(seq "$RUNS"); do java "$@" -cp "$CP" com.sksamuel.hoplite.benchmark.MainKt 20; done |
  awk -F'[= ]' '{c[NR]=$2; w[NR]=$4} END {n=asort(c); asort(w); printf "runs=%d cold_ms median=%d min=%d max=%d | warm_ms median=%d\n", n, c[int((n+1)/2)], c[1], c[n], w[int((n+1)/2)]}'
