package com.sksamuel.hoplite.decoder

import com.sksamuel.hoplite.ArrayNode
import com.sksamuel.hoplite.BooleanNode
import com.sksamuel.hoplite.ConfigFailure
import com.sksamuel.hoplite.ConfigResult
import com.sksamuel.hoplite.DecoderContext
import com.sksamuel.hoplite.DoubleNode
import com.sksamuel.hoplite.LongNode
import com.sksamuel.hoplite.Node
import com.sksamuel.hoplite.PrimitiveNode
import com.sksamuel.hoplite.StringNode
import com.sksamuel.hoplite.ThrowableFailure
import com.sksamuel.hoplite.fp.invalid
import com.sksamuel.hoplite.fp.valid
import kotlin.reflect.KType

class StringDecoder : NonNullableLeafDecoder<String> {
  override fun supports(type: KType): Boolean = type.classifier == String::class
  override fun safeLeafDecode(
    node: Node,
    type: KType,
    context: DecoderContext
  ): ConfigResult<String> = when (node) {
    is StringNode -> node.value.valid()
    is BooleanNode -> node.value.toString().valid()
    is LongNode -> node.value.toString().valid()
    is DoubleNode -> node.value.toString().valid()
    is ArrayNode -> if (context.config.flattenArraysToString) {
      val allPrimitives = node.elements.all { it is PrimitiveNode }
      if (allPrimitives)
        node.elements.map { it as PrimitiveNode }.joinToString(",") { it.value.toString() }.valid()
      else
        ConfigFailure.StringFlattenFailure(node).invalid()
    } else ConfigFailure.DecodeError(node, type).invalid()
    else -> ConfigFailure.DecodeError(node, type).invalid()
  }
}

class DoubleDecoder : NonNullableLeafDecoder<Double> {
  override fun supports(type: KType): Boolean = type.classifier == Double::class
  override fun safeLeafDecode(
    node: Node,
    type: KType,
    context: DecoderContext
  ): ConfigResult<Double> = when (node) {
    is StringNode -> runCatching { node.value.toDouble() }.toValidated {
      when (it) {
        is NumberFormatException -> ConfigFailure.NumberConversionError(node, type)
        else -> ThrowableFailure(it)
      }
    }
    is LongNode -> node.value.toDouble().valid()
    is DoubleNode -> node.value.valid()
    else -> ConfigFailure.DecodeError(node, type).invalid()
  }
}

class FloatDecoder : NonNullableLeafDecoder<Float> {
  override fun supports(type: KType): Boolean = type.classifier == Float::class
  override fun safeLeafDecode(
    node: Node,
    type: KType,
    context: DecoderContext
  ): ConfigResult<Float> = when (node) {
    is StringNode -> runCatching { node.value.toFloat() }.toValidated {
      when (it) {
        is NumberFormatException -> ConfigFailure.NumberConversionError(node, type)
        else -> ThrowableFailure(it)
      }
    }
    is LongNode -> node.value.toFloat().valid()
    is DoubleNode -> node.value.toFloat().valid()
    else -> ConfigFailure.DecodeError(node, type).invalid()
  }
}

class LongDecoder : NonNullableLeafDecoder<Long> {
  override fun supports(type: KType): Boolean = type.classifier == Long::class
  override fun safeLeafDecode(
    node: Node,
    type: KType,
    context: DecoderContext
  ): ConfigResult<Long> = when (node) {
    is StringNode -> runCatching { node.value.toLong() }.toValidated {
      when (it) {
        is NumberFormatException -> ConfigFailure.NumberConversionError(node, type)
        else -> ThrowableFailure(it)
      }
    }
    is LongNode -> node.value.valid()
    else -> ConfigFailure.DecodeError(node, type).invalid()
  }
}

class IntDecoder : NonNullableLeafDecoder<Int> {
  override fun supports(type: KType): Boolean = type.classifier == Int::class
  override fun safeLeafDecode(
    node: Node,
    type: KType,
    context: DecoderContext
  ): ConfigResult<Int> = when (node) {
    is StringNode -> runCatching { node.value.toInt() }.toValidated {
      when (it) {
        is NumberFormatException -> ConfigFailure.NumberConversionError(node, type)
        else -> ThrowableFailure(it)
      }
    }
    // Double.toInt() never fails: it drops the fractional part (1.5 -> 1) and clamps out-of-range
    // values to Int.MIN_VALUE/Int.MAX_VALUE (3_000_000_000.0 -> 2147483647). Only accept whole
    // values within Int range.
    is DoubleNode -> if (node.value in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble() && node.value % 1 == 0.0)
      node.value.toInt().valid()
    else
      ConfigFailure.NumberConversionError(node, type).invalid()
    // Long.toInt() silently truncates when the value is outside Int range — e.g. a JSON
    // integer literal of 3_000_000_000 would arrive as a LongNode and decode to a negative
    // Int. The String path uses toInt() which throws NumberFormatException on overflow, so
    // those callers got a clean error; the LongNode path didn't. Range-check up front.
    is LongNode -> if (node.value in Int.MIN_VALUE..Int.MAX_VALUE)
      node.value.toInt().valid()
    else
      ConfigFailure.NumberConversionError(node, type).invalid()
    else -> ConfigFailure.DecodeError(node, type).invalid()
  }
}

class ByteDecoder : NonNullableLeafDecoder<Byte> {
  override fun supports(type: KType): Boolean = type.classifier == Byte::class
  override fun safeLeafDecode(
    node: Node,
    type: KType,
    context: DecoderContext
  ): ConfigResult<Byte> = when (node) {
    is StringNode -> runCatching { node.value.toByte() }.toValidated {
      when (it) {
        is NumberFormatException -> ConfigFailure.NumberConversionError(node, type)
        else -> ThrowableFailure(it)
      }
    }
    // Int.toByte() wraps around the Byte range, so 300.0 would become 44, that's why we explicitly require it
    // to be within Byte range and whole.
    is DoubleNode -> if (node.value in Byte.MIN_VALUE.toDouble()..Byte.MAX_VALUE.toDouble() && node.value % 1 == 0.0)
      node.value.toInt().toByte().valid()
    else
      ConfigFailure.NumberConversionError(node, type).invalid()
    // Same overflow trap as IntDecoder: LongNode(1000) silently produced a Byte of -24.
    is LongNode -> if (node.value in Byte.MIN_VALUE..Byte.MAX_VALUE)
      node.value.toByte().valid()
    else
      ConfigFailure.NumberConversionError(node, type).invalid()
    else -> ConfigFailure.DecodeError(node, type).invalid()
  }
}

class ShortDecoder : NonNullableLeafDecoder<Short> {
  override fun supports(type: KType): Boolean = type.classifier == Short::class
  override fun safeLeafDecode(
    node: Node,
    type: KType,
    context: DecoderContext
  ): ConfigResult<Short> = when (node) {
    is StringNode -> runCatching { node.value.toShort() }.toValidated {
      when (it) {
        is NumberFormatException -> ConfigFailure.NumberConversionError(node, type)
        else -> ThrowableFailure(it)
      }
    }
    // Int.toShort() wraps around the Short range (40_000 would become a negative Short) and
    // Double.toInt() drops the fractional part, so explicitly require a whole value within Short
    // range. Every Short is exactly representable as a Double, so this is lossless and matches
    // the DoubleNode handling already present in IntDecoder and ByteDecoder.
    is DoubleNode -> if (node.value in Short.MIN_VALUE.toDouble()..Short.MAX_VALUE.toDouble() && node.value % 1 == 0.0)
      node.value.toInt().toShort().valid()
    else
      ConfigFailure.NumberConversionError(node, type).invalid()
    // Same overflow trap as IntDecoder.
    is LongNode -> if (node.value in Short.MIN_VALUE..Short.MAX_VALUE)
      node.value.toShort().valid()
    else
      ConfigFailure.NumberConversionError(node, type).invalid()
    else -> ConfigFailure.DecodeError(node, type).invalid()
  }
}

class BooleanDecoder : NonNullableLeafDecoder<Boolean> {
  override fun supports(type: KType): Boolean = type.classifier == Boolean::class
  override fun safeLeafDecode(
    node: Node,
    type: KType,
    context: DecoderContext
  ): ConfigResult<Boolean> = when (node) {
    is StringNode -> when (node.value.lowercase()) {
      "true", "t", "1", "yes" -> true.valid()
      "false", "f", "0", "no" -> false.valid()
      else -> ConfigFailure.DecodeError(node, type).invalid()
    }
    is BooleanNode -> node.value.valid()
    else -> ConfigFailure.DecodeError(node, type).invalid()
  }
}

