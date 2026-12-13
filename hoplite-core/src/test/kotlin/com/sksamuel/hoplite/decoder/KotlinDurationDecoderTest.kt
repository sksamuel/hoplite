package com.sksamuel.hoplite.decoder

import com.sksamuel.hoplite.DecoderConfig
import com.sksamuel.hoplite.DecoderContext
import com.sksamuel.hoplite.Pos
import com.sksamuel.hoplite.StringNode
import com.sksamuel.hoplite.defaultNodeTransformers
import com.sksamuel.hoplite.defaultParamMappers
import com.sksamuel.hoplite.fp.Validated
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.reflect.typeOf
import kotlin.time.Duration
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds

class KotlinDurationDecoderTest : FunSpec({

  fun ctx() = DecoderContext(
    decoders = defaultDecoderRegistry(),
    paramMappers = defaultParamMappers(),
    nodeTransformers = defaultNodeTransformers(),
    config = DecoderConfig(flattenArraysToString = false, resolveTypesCaseInsensitive = false),
  )

  fun decode(value: String) =
    KotlinDurationDecoder().decode(StringNode(value, Pos.NoPos, DotPath.root), typeOf<Duration>(), ctx())

  test("keeps sub-millisecond precision") {
    decode("10ns") shouldBe Validated.Valid(10.nanoseconds)
    decode("1500 micros") shouldBe Validated.Valid(1500.microseconds)
  }

  test("decodes whole units") {
    decode("30s") shouldBe Validated.Valid(30.seconds)
  }
})
