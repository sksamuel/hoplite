package com.sksamuel.hoplite.decoder

import com.sksamuel.hoplite.ConfigLoaderBuilder
import com.sksamuel.hoplite.DecoderConfig
import com.sksamuel.hoplite.DecoderContext
import com.sksamuel.hoplite.Pos
import com.sksamuel.hoplite.StringNode
import com.sksamuel.hoplite.defaultNodeTransformers
import com.sksamuel.hoplite.defaultParamMappers
import com.sksamuel.hoplite.fp.Validated
import com.sksamuel.hoplite.sources.MapPropertySource
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.Duration
import java.time.Period
import kotlin.reflect.typeOf

class DurationOverflowTest : FunSpec({

  fun ctx() = DecoderContext(
    decoders = defaultDecoderRegistry(),
    paramMappers = defaultParamMappers(),
    nodeTransformers = defaultNodeTransformers(),
    config = DecoderConfig(flattenArraysToString = false, resolveTypesCaseInsensitive = false),
  )

  fun node(value: String) = StringNode(value, Pos.NoPos, DotPath.root)

  test("large microsecond values do not wrap around to a negative duration") {
    DurationDecoder().decode(node("9300000000000000µs"), typeOf<Duration>(), ctx()) shouldBe
      Validated.Valid(Duration.ofSeconds(9_300_000_000L))
  }

  test("a duration that does not fit is reported as invalid instead of throwing") {
    DurationDecoder().decode(node("106751991167301d"), typeOf<Duration>(), ctx())
      .shouldBeInstanceOf<Validated.Invalid<*>>()
    DurationDecoder().decode(node("9223372036854775807h"), typeOf<Duration>(), ctx())
      .shouldBeInstanceOf<Validated.Invalid<*>>()
    KotlinDurationDecoder().decode(node("9223372036854775807m"), typeOf<kotlin.time.Duration>(), ctx())
      .shouldBeInstanceOf<Validated.Invalid<*>>()
  }

  test("a period in weeks that does not fit is reported as invalid instead of throwing") {
    PeriodDecoder().decode(node("306783379w"), typeOf<Period>(), ctx())
      .shouldBeInstanceOf<Validated.Invalid<*>>()
  }

  test("loadConfig returns a failure for an out-of-range duration") {
    data class Config(val timeout: Duration)

    ConfigLoaderBuilder.default()
      .addPropertySource(MapPropertySource(mapOf("timeout" to "106751991167301d")))
      .build()
      .loadConfig<Config>()
      .shouldBeInstanceOf<Validated.Invalid<*>>()
  }
})
