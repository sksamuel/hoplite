package com.sksamuel.hoplite

import com.sksamuel.hoplite.decoder.Decoder
import com.sksamuel.hoplite.decoder.DecoderRegistry
import com.sksamuel.hoplite.decoder.DotPath
import com.sksamuel.hoplite.env.Environment
import com.sksamuel.hoplite.fp.Validated
import com.sksamuel.hoplite.report.Print
import com.sksamuel.hoplite.resolver.Resolving
import com.sksamuel.hoplite.resolver.context.ContextResolverMode
import com.sksamuel.hoplite.transformer.NodeTransformer
import kotlin.reflect.KParameter
import kotlin.reflect.KType

/**
 * A context object used during the preprocessing and decode stages.
 *
 * Contains access to the [DecoderRegistry] and [ParameterMapper]s and configuration settings.
 * Can be used to add metadata about the decoding process.
 *
 * Decoders should use this object to report which nodes have been used.
 */
data class DecoderContext(
  val decoders: DecoderRegistry,
  val paramMappers: List<ParameterMapper>,
  val nodeTransformers: List<NodeTransformer>,
  val reporter: Reporter = Reporter(),
  // these are the dot paths for every config value - overridden or not, that was used
  val usedPaths: MutableSet<DotPath> = mutableSetOf(),
  // this tracks the types that a node was marshalled into
  val used: MutableMap<DotPath, NodeState> = mutableMapOf(),
  val metadata: MutableMap<String, Any?> = mutableMapOf(),
  val config: DecoderConfig = DecoderConfig(flattenArraysToString = false, resolveTypesCaseInsensitive = false),
  val environment: Environment? = null,
  val resolvers: Resolving = Resolving.empty,
  // determines if we should error when a context resolver cannot find a substitution
  val contextResolverMode: ContextResolverMode = ContextResolverMode.ErrorOnUnresolved,
  val sealedTypeDiscriminatorField: String? = null,
  val reportPrintFn: Print = { println(it) }, // provides access to print warnings etc
  // when true, values still containing ${...} after preprocessing fail decoding (preprocessor mode only)
  val checkUnresolvedSubstitutions: Boolean = false,
) {

  // every type a path was decoded to, as decoders may try several alternatives such as constructors or sealed
  // subtypes. a list, as types that differ only in their annotations are equal, so a set would drop them
  internal val usedTypes: MutableMap<DotPath, MutableList<KType>> = mutableMapOf()

  /**
   * Returns a [Decoder] for type [type].
   */
  fun decoder(type: KType): Validated<ConfigFailure, Decoder<*>> = decoders.decoder(type)

  /**
   * Returns a [Decoder] for type [KParameter].
   */
  fun decoder(type: KParameter): Validated<ConfigFailure, Decoder<*>> = decoder(type.type)

  /**
   * Marks a node as marshalled into the given [type] with the resolved value [value].
   */
  fun used(node: Node, type: KType, value: Any?) {
    val types = usedTypes.getOrPut(node.path) { mutableListOf() }
    // keep the type of a state that was put in [used] directly
    listOfNotNull(this.used[node.path]?.type, type).forEach { t ->
      if (types.none { it.sameWithAnnotations(t) }) types.add(t)
    }
    this.used[node.path] = NodeState(node, true, value, type)
  }

  /**
   * Adds a [row] to the named [section] in the report.
   */
  @Deprecated("Use reporter.report", ReplaceWith("reporter.report(section, row)"))
  fun report(section: String, row: Map<String, Any?>) = reporter.report(section, row)

  companion object {
    val zero = DecoderContext(DecoderRegistry.zero, emptyList(), emptyList(), resolvers = Resolving(emptyList(), Undefined))
  }
}

// KType equality ignores annotations, including the ones on type arguments
private fun KType.sameWithAnnotations(other: KType): Boolean =
  this == other && annotations == other.annotations &&
    arguments.zip(other.arguments).all { (a, b) ->
      val at = a.type
      val bt = b.type
      if (at == null || bt == null) at == bt else at.sameWithAnnotations(bt)
    }

data class NodeState(
  val node: Node,
  val used: Boolean,
  val value: Any?, // the value assigned when this node was used
  val type: KType?,
  val secret: Boolean = false, // if this node is a secret
)

data class DecoderConfig(
  val flattenArraysToString: Boolean,
  val resolveTypesCaseInsensitive: Boolean,
)

data class DecodedPath(
  val path: DotPath,
  val sourceKey: String?,
  val pos: Pos,
)
