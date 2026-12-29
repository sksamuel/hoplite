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
import java.util.Locale
import kotlin.reflect.full.createType

class LocaleDecoderTest : FunSpec({

  fun ctx() = DecoderContext(
    decoders = defaultDecoderRegistry(),
    paramMappers = defaultParamMappers(),
    nodeTransformers = defaultNodeTransformers(),
    config = DecoderConfig(flattenArraysToString = false, resolveTypesCaseInsensitive = false),
  )

  fun decode(value: String) =
    LocaleDecoder().decode(StringNode(value, Pos.NoPos, DotPath.root), Locale::class.createType(), ctx())

  test("decodes a BCP 47 language tag") {
    decode("en-GB") shouldBe Validated.Valid(Locale.forLanguageTag("en-GB"))
  }

  test("decodes the underscore form used in config files instead of returning und") {
    decode("en_GB") shouldBe Validated.Valid(Locale.forLanguageTag("en-GB"))
    decode("es_US") shouldBe Validated.Valid(Locale.forLanguageTag("es-US"))
    decode("zh_Hans_CN") shouldBe Validated.Valid(Locale.forLanguageTag("zh-Hans-CN"))
  }

  test("rejects a value that is not a language tag instead of returning und") {
    val invalid = decode("!!!").shouldBeInstanceOf<Validated.Invalid<ConfigFailure>>()
    invalid.error.shouldBeInstanceOf<ConfigFailure.DecodeError>()
  }
})
