@file:Suppress("RegExpRedundantEscape")

package com.sksamuel.hoplite.preprocessor

import com.sksamuel.hoplite.ArrayNode
import com.sksamuel.hoplite.CommonMetadata
import com.sksamuel.hoplite.ConfigResult
import com.sksamuel.hoplite.MapNode
import com.sksamuel.hoplite.Node
import com.sksamuel.hoplite.StringNode
import com.sksamuel.hoplite.fp.valid
import com.sksamuel.hoplite.DecoderContext
import com.sksamuel.hoplite.transformer.PathNormalizer
import com.sksamuel.hoplite.valueOrNull
import com.sksamuel.hoplite.withMeta

/**
 * Replaces strings of the form {{path}} by looking up path in the parsed config.
 * Defaults can also be applied in case the path does not exist: {{var:-some.path}}
 */
object LookupPreprocessor : Preprocessor {

  // Redundant escaping required for Android support.
  // The `(?!\{)` skips `${{...}}` placeholders so this preprocessor does not mangle context-resolver
  // syntax such as `${{ env:VAR :- fallback }}` (gh-472).
  private val regex1 = "\\$\\{(?!\\{)(.*?)\\}".toRegex()

  // react syntax {{a.b.c}}
  // The `(?<!\$)` skips `${{...}}` (which is context-resolver syntax, handled elsewhere).
  private val regex2 = "(?<!\\$)\\{\\{(.*?)\\}\\}".toRegex()
  private val valueWithDefaultRegex = "(.*?):-(.*?)".toRegex()

  override fun process(node: Node, context: DecoderContext): ConfigResult<Node> {

    // When PathNormalizer is active it has lowercased and stripped -/_ from every tree key, so the
    // lookup key must be normalized the same way or a cased/dashed path would no longer match (#503).
    // transformPathElement leaves '.' untouched, so it can be applied to the whole dotted path —
    // this mirrors how ConfigParser.prefixedNode normalizes a prefix before atPath.
    fun lookup(key: String): String? {
      val normalizedKey =
        if (context.nodeTransformers.contains(PathNormalizer)) PathNormalizer.transformPathElement(key) else key
      // Numbers and booleans from JSON, HOCON or TOML sources are LongNode/DoubleNode/BooleanNode,
      // not StringNode, and must be substituted too.
      return node.atPath(normalizedKey).valueOrNull()
    }

    fun replace(node: StringNode, regex: Regex): StringNode {
      val value = regex.replace(node.value) { result ->
        val key = result.groupValues[1]
        when (val matchWithDefault = valueWithDefaultRegex.matchEntire(key)) {
          // no default, so we use the env key or return whatever the original string was
          null -> lookup(key) ?: result.value
          // lookup with default value fallback
          else -> matchWithDefault.let { m -> lookup(m.groups[1]!!.value) ?: m.groups[2]!!.value }
        }
      }
      return if (value == node.value) node else
        node.copy(value = value).withMeta(CommonMetadata.UnprocessedValue, node.value)
    }

    fun handle(n: Node): Node = when (n) {
      is MapNode -> {
        val value = if (n.value is StringNode) replace(replace(n.value, regex1), regex2) else n.value
        MapNode(n.map.map { (k, v) -> k to handle(v) }.toMap(), n.pos, n.path, value, meta = n.meta, delimiter = n.delimiter, sourceKey = n.sourceKey)
      }
      is ArrayNode -> ArrayNode(n.elements.map { handle(it) }, n.pos, n.path, meta = n.meta, delimiter = n.delimiter, sourceKey = n.sourceKey)
      is StringNode -> replace(replace(n, regex1), regex2)
      else -> n
    }

    return handle(node).valid()
  }
}
