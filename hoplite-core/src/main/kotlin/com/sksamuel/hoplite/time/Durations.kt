package com.sksamuel.hoplite.time

import com.sksamuel.hoplite.ConfigFailure
import com.sksamuel.hoplite.ConfigResult
import com.sksamuel.hoplite.fp.flatMap
import com.sksamuel.hoplite.fp.invalid
import com.sksamuel.hoplite.toValidated
import java.time.Duration
import java.time.temporal.ChronoUnit

enum class DurationUnit {
  Day, Hour, Minute, Second, Millisecond, Microsecond, Nanosecond
}

object Durations {
  val unitMappings = listOf(
    "d day days" to DurationUnit.Day,
    "h hour hours" to DurationUnit.Hour,
    "m min mins minute minutes" to DurationUnit.Minute,
    "s sec secs second seconds" to DurationUnit.Second,
    "ms milli millis millisecond milliseconds" to DurationUnit.Millisecond,
    "µs micro microsecond micros microseconds" to DurationUnit.Microsecond,
    "ns nano nanos nanosecond nanoseconds" to DurationUnit.Nanosecond
  ).flatMap { (tokens, duration) ->
    tokens.split(' ').map { it to duration }
  }.toMap()
}

fun parseDuration(s: String): ConfigResult<Duration> {
  val unit = s.trim().reversed().takeWhile { it.isLetter() }.reversed()
  return runCatching { s.trim().dropLast(unit.length).trim().toLong() }
    .toValidated { ConfigFailure.Generic("Cannot parse $s to into value/units") }
    .flatMap { value ->
      val durationUnit = Durations.unitMappings[unit]
        ?: return@flatMap ConfigFailure.Generic("Unknown duration unit $unit").invalid()
      // The Duration factories throw ArithmeticException when the value does not fit, which
      // escaped loadConfig as a raw exception. Report it as a config failure instead.
      runCatching {
        when (durationUnit) {
          DurationUnit.Day -> Duration.ofDays(value)
          DurationUnit.Hour -> Duration.ofHours(value)
          DurationUnit.Minute -> Duration.ofMinutes(value)
          DurationUnit.Second -> Duration.ofSeconds(value)
          DurationUnit.Millisecond -> Duration.ofMillis(value)
          // value * 1000 silently wrapped around for large values and produced a negative duration.
          DurationUnit.Microsecond -> Duration.of(value, ChronoUnit.MICROS)
          DurationUnit.Nanosecond -> Duration.ofNanos(value)
        }
      }.toValidated { ConfigFailure.Generic("Duration $s is out of range") }
    }
}
