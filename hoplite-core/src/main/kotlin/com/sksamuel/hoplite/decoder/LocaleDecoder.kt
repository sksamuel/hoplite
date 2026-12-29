package com.sksamuel.hoplite.decoder

import com.sksamuel.hoplite.ConfigFailure
import com.sksamuel.hoplite.ConfigResult
import com.sksamuel.hoplite.DecoderContext
import com.sksamuel.hoplite.Node
import com.sksamuel.hoplite.StringNode
import com.sksamuel.hoplite.fp.invalid
import com.sksamuel.hoplite.fp.valid
import java.util.Locale
import kotlin.reflect.KType

class LocaleDecoder : NullHandlingDecoder<Locale> {

  override fun supports(type: KType): Boolean = type.classifier == Locale::class

  override fun safeDecode(
    node: Node,
    type: KType,
    context: DecoderContext
  ): ConfigResult<Locale> = when (node) {
    is StringNode -> {
      // Locale.forLanguageTag only accepts BCP 47 tags with hyphens, so the common
      // underscore form used in config files (en_GB, es_US) silently decoded to the
      // undefined locale "und" instead of the intended locale. Normalise underscores
      // to hyphens first, and report a decode error for values that still do not parse
      // as a language tag rather than silently returning "und".
      val tag = node.value.replace('_', '-')
      val locale = Locale.forLanguageTag(tag)
      if (locale.language.isEmpty() && !tag.equals("und", ignoreCase = true) &&
        !tag.startsWith("x-", ignoreCase = true))
        ConfigFailure.DecodeError(node, type).invalid()
      else
        locale.valid()
    }
    else -> ConfigFailure.DecodeError(node, type).invalid()
  }
}
