package com.sksamuel.hoplite.decoder

import com.sksamuel.hoplite.ConfigFailure
import com.sksamuel.hoplite.DecoderConfig
import com.sksamuel.hoplite.DecoderContext
import com.sksamuel.hoplite.LongNode
import com.sksamuel.hoplite.Pos
import com.sksamuel.hoplite.defaultNodeTransformers
import com.sksamuel.hoplite.defaultParamMappers
import com.sksamuel.hoplite.fp.Validated
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.Year
import kotlin.reflect.full.createType

class YearDecoderTest : FunSpec({

  fun ctx() = DecoderContext(
    decoders = defaultDecoderRegistry(),
    paramMappers = defaultParamMappers(),
    nodeTransformers = defaultNodeTransformers(),
    config = DecoderConfig(flattenArraysToString = false, resolveTypesCaseInsensitive = false),
  )

  fun decode(value: Long) =
    YearDecoder().decode(LongNode(value, Pos.NoPos, DotPath.root), Year::class.createType(), ctx())

  test("decodes a LongNode within the Year range") {
    decode(2026) shouldBe Validated.Valid(Year.of(2026))
  }

  test("rejects a LongNode above Year.MAX_VALUE instead of throwing") {
    val invalid = decode(Year.MAX_VALUE + 1L).shouldBeInstanceOf<Validated.Invalid<ConfigFailure>>()
    invalid.error.shouldBeInstanceOf<ConfigFailure.DecodeError>()
  }

  test("rejects a LongNode outside Int range instead of wrapping it") {
    // 4294969322 wraps to 2026 when narrowed to Int.
    val invalid = decode(4_294_969_322L).shouldBeInstanceOf<Validated.Invalid<ConfigFailure>>()
    invalid.error.shouldBeInstanceOf<ConfigFailure.DecodeError>()
  }
})
