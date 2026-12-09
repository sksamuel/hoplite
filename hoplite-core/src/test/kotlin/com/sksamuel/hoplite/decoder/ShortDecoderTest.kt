package com.sksamuel.hoplite.decoder

import com.sksamuel.hoplite.ConfigFailure
import com.sksamuel.hoplite.DecoderConfig
import com.sksamuel.hoplite.DecoderContext
import com.sksamuel.hoplite.Pos
import com.sksamuel.hoplite.StringNode
import com.sksamuel.hoplite.defaultNodeTransformers
import com.sksamuel.hoplite.defaultParamMappers
import com.sksamuel.hoplite.fp.Validated
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.reflect.full.createType

class ShortDecoderTest : FunSpec({

  // ShortDecoder wrapped NumberFormatException in a ThrowableFailure, so a non-numeric string
  // produced an error message containing the whole stack trace, unlike Int/Long/Byte decoders
  // which report a NumberConversionError.
  fun ctx() = DecoderContext(
    decoders = defaultDecoderRegistry(),
    paramMappers = defaultParamMappers(),
    nodeTransformers = defaultNodeTransformers(),
    config = DecoderConfig(flattenArraysToString = false, resolveTypesCaseInsensitive = false),
  )

  test("ShortDecoder on a non-numeric StringNode returns a NumberConversionError") {
    val node = StringNode("abc", Pos.NoPos, DotPath.root)
    val result = ShortDecoder().decode(node, Short::class.createType(), ctx())
    val invalid = result.shouldBeInstanceOf<Validated.Invalid<ConfigFailure>>()
    invalid.error.shouldBeInstanceOf<ConfigFailure.NumberConversionError>()
  }

  test("ShortDecoder on a numeric StringNode decodes successfully") {
    val node = StringNode("123", Pos.NoPos, DotPath.root)
    val result = ShortDecoder().decode(node, Short::class.createType(), ctx())
    result shouldBe Validated.Valid(123.toShort())
  }
})
