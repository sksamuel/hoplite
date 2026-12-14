package com.sksamuel.hoplite.yaml

import com.sksamuel.hoplite.ConfigLoaderBuilder
import com.sksamuel.hoplite.addResourceSource
import com.sksamuel.hoplite.sources.SystemPropertiesPropertySource
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

// gh-518: system properties set elements of a list from a YAML file by index, e.g. -Dprefix.list.0.foo=first
class Issue518Test : FunSpec({

  data class Item(val foo: String, val bar: String)
  data class Cfg(val list: List<Item>)

  val fromYaml = listOf(Item("first element", "first element"), Item("second element", "second element"))

  fun builder(props: Map<String, String>, prefix: String, lookup: Boolean, yaml: Boolean = true) =
    ConfigLoaderBuilder.defaultWithoutPropertySources()
      .addPropertySource(SystemPropertiesPropertySource(systemPropertiesMap = { props }, prefix = prefix))
      .apply { if (yaml) addResourceSource("/issue518.yml") }
      .withAmbientSourceLookup(lookup)

  // a custom prefix, the default config.override. prefix, and no prefix
  val prefixes = listOf("prefix.", SystemPropertiesPropertySource.DEFAULT_PREFIX, "")

  test("a system property sets a field of one element of a YAML list") {
    prefixes.forEach { prefix ->
      listOf(true, false).forEach { lookup ->
        builder(mapOf("${prefix}list.0.foo" to "first"), prefix, lookup)
          .build().loadConfigOrThrow<Cfg>() shouldBe
          Cfg(listOf(Item("first", "first element"), Item("second element", "second element")))
      }
    }
  }

  test("system properties append an element to a YAML list") {
    prefixes.forEach { prefix ->
      listOf(true, false).forEach { lookup ->
        builder(mapOf("${prefix}list.2.foo" to "third", "${prefix}list.2.bar" to "third"), prefix, lookup)
          .strict().build().loadConfigOrThrow<Cfg>() shouldBe Cfg(fromYaml + Item("third", "third"))
      }
    }
  }

  test("system properties give a whole list by index, with no YAML list") {
    prefixes.forEach { prefix ->
      listOf(true, false).forEach { lookup ->
        builder(
          mapOf(
            "${prefix}list.1.foo" to "second", "${prefix}list.1.bar" to "second",
            "${prefix}list.0.foo" to "first", "${prefix}list.0.bar" to "first",
          ),
          prefix,
          lookup,
          yaml = false,
        ).strict().build().loadConfigOrThrow<Cfg>() shouldBe Cfg(listOf(Item("first", "first"), Item("second", "second")))
      }
    }
  }
})
