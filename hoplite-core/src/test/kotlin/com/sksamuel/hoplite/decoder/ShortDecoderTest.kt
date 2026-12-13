package com.sksamuel.hoplite.decoder

import com.sksamuel.hoplite.ConfigFailure
import com.sksamuel.hoplite.DecoderConfig
import com.sksamuel.hoplite.DecoderContext
import com.sksamuel.hoplite.DoubleNode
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

  // A whole, in-range DoubleNode should decode just like it does for IntDecoder and ByteDecoder.
  // JSON/YAML/HOCON can represent an integer literal such as `67.0` as a DoubleNode, so a Short
  // field would previously fail to decode a value that an Int or Byte field accepts.
  test("ShortDecoder on a whole, in-range DoubleNode decodes successfully") {
    val node = DoubleNode(67.0, Pos.NoPos, DotPath.root)
    val result = ShortDecoder().decode(node, Short::class.createType(), ctx())
    result shouldBe Validated.Valid(67.toShort())
  }

  test("ShortDecoder on a DoubleNode larger than Short.MAX_VALUE returns Invalid, not a truncated Short") {
    val node = DoubleNode(40_000.0, Pos.NoPos, DotPath.root)
    val result = ShortDecoder().decode(node, Short::class.createType(), ctx())
    val invalid = result.shouldBeInstanceOf<Validated.Invalid<ConfigFailure>>()
    invalid.error.shouldBeInstanceOf<ConfigFailure.NumberConversionError>()
  }

  test("ShortDecoder on a fractional DoubleNode returns Invalid, not a rounded Short") {
    val node = DoubleNode(1.5, Pos.NoPos, DotPath.root)
    val result = ShortDecoder().decode(node, Short::class.createType(), ctx())
    result.shouldBeInstanceOf<Validated.Invalid<ConfigFailure>>()
  }

  test("ShortDecoder on a NaN DoubleNode returns Invalid") {
    val node = DoubleNode(Double.NaN, Pos.NoPos, DotPath.root)
    val result = ShortDecoder().decode(node, Short::class.createType(), ctx())
    result.shouldBeInstanceOf<Validated.Invalid<ConfigFailure>>()
  }
})
