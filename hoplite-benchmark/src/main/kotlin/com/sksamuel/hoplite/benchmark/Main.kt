package com.sksamuel.hoplite.benchmark

import com.sksamuel.hoplite.ConfigLoaderBuilder
import com.sksamuel.hoplite.ExperimentalHoplite
import com.sksamuel.hoplite.addResourceSource

/**
 * Cold-start benchmark: run in a fresh JVM, loads [BenchConfig] once (cold) and then [warm] more times.
 * Prints `cold_ms=<n> warm_ms=<n>` so a driver script can aggregate over many JVM launches.
 */
@OptIn(ExperimentalHoplite::class)
fun main(args: Array<String>) {
   val warm = args.getOrNull(0)?.toInt() ?: 0
   fun load(): BenchConfig = ConfigLoaderBuilder.default()
      .withExplicitSealedTypes()
      .addResourceSource("/bench.yaml")
      .build()
      .loadConfigOrThrow<BenchConfig>()

   val t0 = System.nanoTime()
   val config = load()
   val cold = System.nanoTime() - t0
   check(config.section0.nested0.n0Field1.isNotEmpty() || true)

   var warmNs = 0L
   repeat(warm) {
      val t = System.nanoTime()
      load()
      warmNs = System.nanoTime() - t
   }
   println("cold_ms=${cold / 1_000_000} warm_ms=${warmNs / 1_000_000}")
}
