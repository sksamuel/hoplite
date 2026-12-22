package com.sksamuel.hoplite.preprocessor

import com.sksamuel.hoplite.BooleanNode
import com.sksamuel.hoplite.ConfigLoaderBuilder
import com.sksamuel.hoplite.ConfigResult
import com.sksamuel.hoplite.DoubleNode
import com.sksamuel.hoplite.LongNode
import com.sksamuel.hoplite.MapNode
import com.sksamuel.hoplite.Node
import com.sksamuel.hoplite.Pos
import com.sksamuel.hoplite.PropertySource
import com.sksamuel.hoplite.PropertySourceContext
import com.sksamuel.hoplite.StringNode
import com.sksamuel.hoplite.decoder.DotPath
import com.sksamuel.hoplite.fp.valid
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class LookupPreprocessorNonStringValueTest : FunSpec({

  // JSON, HOCON and TOML sources produce LongNode, DoubleNode and BooleanNode for unquoted values,
  // so a lookup of such a key must be substituted just like a lookup of a string value.
  test("lookup of a number or boolean value is substituted") {
    data class Server(val url: String, val ratio: String, val tls: String)
    data class Cfg(val server: Server)

    val source = object : PropertySource {
      override fun source(): String = "test"
      override fun node(context: PropertySourceContext): ConfigResult<Node> {
        val server = DotPath("server")
        return MapNode(
          mapOf(
            "server" to MapNode(
              mapOf(
                "port" to LongNode(8080, Pos.NoPos, server.with("port")),
                "load" to DoubleNode(0.75, Pos.NoPos, server.with("load")),
                "secure" to BooleanNode(true, Pos.NoPos, server.with("secure")),
                "url" to StringNode("http://localhost:{{server.port}}", Pos.NoPos, server.with("url")),
                "ratio" to StringNode("\${server.load}", Pos.NoPos, server.with("ratio")),
                "tls" to StringNode("tls={{server.secure}}", Pos.NoPos, server.with("tls")),
              ),
              Pos.NoPos,
              server,
            )
          ),
          Pos.NoPos,
          DotPath.root,
        ).valid()
      }
    }

    val cfg = ConfigLoaderBuilder.defaultWithoutPropertySources()
      .addPropertySource(source)
      .build()
      .loadConfigOrThrow<Cfg>()

    cfg.server shouldBe Server(url = "http://localhost:8080", ratio = "0.75", tls = "tls=true")
  }
})
