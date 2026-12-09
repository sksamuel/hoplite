package com.sksamuel.hoplite.decoder

import com.sksamuel.hoplite.ConfigFailure
import com.sksamuel.hoplite.ConfigResult
import com.sksamuel.hoplite.DecoderContext
import com.sksamuel.hoplite.MapNode
import com.sksamuel.hoplite.Node
import com.sksamuel.hoplite.NullNode
import com.sksamuel.hoplite.PrimitiveNode
import com.sksamuel.hoplite.StringNode
import com.sksamuel.hoplite.Undefined
import com.sksamuel.hoplite.codegen.GeneratedFactories
import com.sksamuel.hoplite.decodedPaths
import com.sksamuel.hoplite.fp.NonEmptyList
import com.sksamuel.hoplite.fp.Validated
import com.sksamuel.hoplite.fp.ValidatedNel
import com.sksamuel.hoplite.fp.flatMap
import com.sksamuel.hoplite.fp.invalid
import com.sksamuel.hoplite.fp.sequence
import com.sksamuel.hoplite.fp.valid
import com.sksamuel.hoplite.internal.UnresolvedSubstitutionChecker
import com.sksamuel.hoplite.isDefined
import com.sksamuel.hoplite.simpleName
import kotlinx.coroutines.runBlocking
import java.lang.reflect.InvocationTargetException
import kotlin.reflect.KClass
import kotlin.reflect.KFunction
import kotlin.reflect.KParameter
import kotlin.reflect.KType

class DataClassDecoder : NullHandlingDecoder<Any> {

  override fun supports(type: KType): Boolean {
    return when (type.classifier is KClass<*>) {
      true -> {
        val kclass = type.classifier as KClass<*>
        // we don't handle sealed in here as we have a custom sealed decoder
        kclass.java.mayBeDataClass() && kclass.isData && !kclass.isSealed && !kclass.isInline()
      }
      false -> false
    }
  }

  override fun decode(
    node: Node,
    type: KType,
    context: DecoderContext,
  ): ConfigResult<Any> =
    // unlike most NullHandlingDecoders, we defer null handling to see if constructors with default args apply
    safeDecode(node, type, context)

  override fun safeDecode(node: Node, type: KType, context: DecoderContext): ConfigResult<Any> =
    when (val result = decodeWithMatchCount(node, type, context)) {
      is Validated.Valid -> result.value.value.valid()
      is Validated.Invalid -> when (node) {
        // for Undefined and NullNode, fall back to the NullHandlingDecoder null value or errors
        is Undefined, is NullNode -> super.decode(node, type, context)
        else -> result
      }
    }

  /**
   * The decoded [value] along with the number of constructor parameters that were matched by a defined config
   * node, as opposed to being left to their defaults.
   */
  internal data class Decoded(val value: Any, val matchedParams: Int)

  internal fun decodeWithMatchCount(node: Node, type: KType, context: DecoderContext): ConfigResult<Decoded> {

    val kclass = type.classifier as KClass<*>

    // classes compiled with the Hoplite compiler plugin are bound without reflection
    GeneratedFactories.find(kclass)?.let { return GeneratedDataClassDecoder(it).decodeWithMatchCount(node, type, context) }

    if (kclass.constructors.isEmpty()) {
      val instance = kclass.objectInstance
      if (instance != null && node is StringNode && node.value == type.simpleName.substringAfter("$")) {
        return Decoded(instance, 0).valid()
      }
      return ConfigFailure.DataClassWithoutConstructor(kclass).invalid()
    }

    if (node is PrimitiveNode && node !is NullNode) {
      val valueConstructor = kclass.constructors.find { it.parameters.size == 1 && it.parameters[0].name == "value" }
      return if (valueConstructor != null) {
        context.decoder(valueConstructor.parameters[0])
          .flatMap { it.decode(node, valueConstructor.parameters[0].type, context) }
          .map { valueConstructor.parameters[0] to it }
          .mapInvalid { ConfigFailure.ValueTypeFailure(kclass, valueConstructor.parameters[0], it) }
          .flatMap { construct(type, valueConstructor, mapOf(it)) }
          .map { Decoded(it, 1) }
      } else {
        ConfigFailure.DecodeError(node, type).invalid()
      }
    }

    data class Arg(
      val parameter: KParameter,
      val configName: String, // the config value name that was used, as determined by param mappers
      val value: Any?,
      val node: Node, // the resolved node that provided the value
    )

    data class Constructor(
      val constructor: KFunction<Any>,
      val args: List<Arg>,
      val omittedNodes: List<Node>
    )

    val constructors = kclass.constructors.map { constructor ->
      val omittedNodes = mutableListOf<Node>()

      // create a map of parameter to value. in the case of defaults, we skip the parameter completely.
      val args: ValidatedNel<ConfigFailure, List<Arg>> = constructor.parameters.mapNotNull { param ->

        var usedName = "<<undefined>>"

        // use parameter mappers to retrieve alternative names, then try each one in turn
        // until we find one that is defined
        val names = context.paramMappers.flatMap { it.map(param, constructor, kclass) }

        fun nameLookup(name: String): Node {
          var atKey = node.atKey(name)
          // check if the node has a key matching a transformed path element
          if (atKey is Undefined) atKey = node.atKey(
            context.nodeTransformers.fold(name) { n, transformer -> transformer.transformPathElement(n) }
          )
          // also check the source key, as parameter mappers may be referring to the source name
          if (atKey is Undefined) atKey = node.atSourceKey(name)
          return atKey
        }

        // every alternative name is marked as used so strict can detect that overrides were 'used' too.
        names.forEach {
          context.usedPaths.add(nameLookup(it).path)
        }

        val n = names.fold<String, Node>(Undefined) { n, name ->
          if (n.isDefined) n else {
            usedName = name
            nameLookup(name)
          }
        }

        when {
          // if we have no value for this parameter at all, and it is optional we can skip it, and
          // kotlin will use the default
          param.isOptional && n is Undefined -> null
          else ->
            context.decoder(param).flatMap { decoder ->
              runBlocking {
                context.resolvers.resolve(n, param.name ?: "unknown", kclass, context).flatMap { resolvedNode ->
                  if (param.isOptional && resolvedNode is Undefined) {
                    omittedNodes.add(n)
                    null.valid()
                  } else {
                    checkUnresolved(resolvedNode, decoder, context).flatMap {
                      decoder.decode(resolvedNode, param.type, context).map { decoded ->
                        Arg(param, usedName, decoded, n)
                      }
                    }
                  }
                }
              }
            }.mapInvalid { ConfigFailure.ParamFailure(param, it) }
        }
      }.sequence().map { it.filterNotNull() }

      args.onSuccess { argList -> argList.forEach { context.used(it.node, it.parameter.type, it.value) } }
      args.map { Constructor(constructor, it, omittedNodes) }
    }

    // see if one of the constructors worked
    val firstValidOrLastInvalidArgs: Validated<NonEmptyList<ConfigFailure>, Constructor> = constructors
      .find { it is Validated.Valid } ?: constructors.last { it is Validated.Invalid }

    return firstValidOrLastInvalidArgs.fold(
      {
        // wrap in an error containing each individual error
        ConfigFailure.DataClassFieldErrors(it, type, node.pos).invalid()
      },
      { constructor ->
        construct(
          type = type,
          constructor = constructor.constructor,
          args = constructor.args.associate { it.parameter to it.value }
        ).map { value ->
          constructor.omittedNodes.forEach { omitted ->
            omitted.decodedPaths().mapTo(context.usedPaths) { it.path }
          }
          Decoded(value, constructor.args.count { it.node.isDefined })
        }
      }
    )
  }

  /**
   * Reports unresolved substitutions in [node] before [decoder] sees it, so only values the bound class refers to
   * are checked (gh-602). A nested data class checks its own fields, so keys it doesn't bind aren't checked. Any
   * other decoder may consume its whole node, and some (such as Hikari's) act on it while decoding, so the whole
   * node is checked first.
   */
  private fun checkUnresolved(node: Node, decoder: Decoder<*>, context: DecoderContext): ConfigResult<Node> =
    if (!context.checkUnresolvedSubstitutions || (decoder.isDataClassDecoder() && node is MapNode)) node.valid()
    else UnresolvedSubstitutionChecker.process(node)

  private fun <A> construct(
    type: KType,
    constructor: KFunction<A>,
    args: Map<KParameter, Any?>
  ): ConfigResult<A> {
    return try {
      constructor.callBy(args).valid()
    } catch (e: InvocationTargetException) {
      ConfigFailure.InvalidConstructorParameters(type, constructor, args, e.cause ?: e).invalid()
    } catch (e: IllegalArgumentException) {
      ConfigFailure.InvalidConstructorParameters(type, constructor, args, e.cause ?: e).invalid()
    }
  }
}
