package com.sksamuel.hoplite

import com.sksamuel.hoplite.sources.EnvironmentVariablesPropertySource
import com.sksamuel.hoplite.sources.SystemPropertiesPropertySource
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.util.SortedSet

// Strict mode sees the elements of a list given only by index from env vars or system properties as used
class StrictModeIndexedListTest : FunSpec({

  data class Item(val foo: String, val bar: String) : Comparable<Item> {
    override fun compareTo(other: Item): Int = foo.compareTo(other.foo)
  }

  data class Cfg(val list: List<Item>, val set: Set<Item>, val sorted: SortedSet<Item>)

  val expected = Cfg(
    listOf(Item("a", "1"), Item("b", "2")),
    setOf(Item("a", "1"), Item("b", "2")),
    sortedSetOf(Item("a", "1"), Item("b", "2")),
  )

  fun props(key: (String, Int, String) -> String) = listOf("list", "set", "sorted").flatMap { name ->
    listOf(key(name, 0, "foo") to "a", key(name, 0, "bar") to "1", key(name, 1, "foo") to "b", key(name, 1, "bar") to "2")
  }.toMap()

  fun load(source: PropertySource, lookup: Boolean) = ConfigLoaderBuilder.defaultWithoutPropertySources()
    .addPropertySource(source)
    .withAmbientSourceLookup(lookup)
    .strict()
    .build()
    .loadConfigOrThrow<Cfg>()

  test("unprefixed system properties give lists by index in strict mode") {
    val sysprops = props { name, i, field -> "$name.$i.$field" }
    listOf(true, false).forEach { lookup ->
      load(SystemPropertiesPropertySource(systemPropertiesMap = { sysprops }, prefix = ""), lookup) shouldBe expected
    }
  }

  test("unprefixed environment variables give lists by index in strict mode") {
    val env = props { name, i, field -> "${name}_${i}_$field".uppercase() }
    listOf(true, false).forEach { lookup ->
      load(EnvironmentVariablesPropertySource(environmentVariableMap = { env }), lookup) shouldBe expected
    }
  }
})
