package com.sksamuel.hoplite.time

import com.sksamuel.hoplite.ConfigFailure
import com.sksamuel.hoplite.ConfigResult
import com.sksamuel.hoplite.fp.flatMap
import com.sksamuel.hoplite.fp.invalid
import com.sksamuel.hoplite.fp.valid
import com.sksamuel.hoplite.toValidated
import java.time.Period

enum class PeriodUnit {
  Day, Week, Month, Year
}

object Periods {
  val unitMappings = listOf(
    "d day days" to PeriodUnit.Day,
    "w week weeks" to PeriodUnit.Week,
    "m month months" to PeriodUnit.Month,
    "y year years" to PeriodUnit.Year
  ).flatMap { (tokens, duration) ->
    tokens.split(' ').map { it to duration }
  }.toMap()
}

fun parsePeriod(s: String): ConfigResult<Period> {
  val unit = s.trim().reversed().takeWhile { it.isLetter() }.reversed()
  return runCatching { s.trim().dropLast(unit.length).trim().toInt() }
    .toValidated { ConfigFailure.Generic("Cannot parse $s to into value/units") }
    .flatMap { value ->
      when (Periods.unitMappings[unit]) {
        PeriodUnit.Day -> Period.ofDays(value).valid()
        // Period.ofWeeks throws ArithmeticException when value * 7 overflows an Int, which
        // escaped loadConfig as a raw exception. Report it as a config failure instead.
        PeriodUnit.Week -> runCatching { Period.ofWeeks(value) }
          .toValidated { ConfigFailure.Generic("Period $s is out of range") }
        PeriodUnit.Month -> Period.ofMonths(value).valid()
        PeriodUnit.Year -> Period.ofYears(value).valid()
        null -> ConfigFailure.Generic("Unknown period unit $unit").invalid()
      }
    }
}
