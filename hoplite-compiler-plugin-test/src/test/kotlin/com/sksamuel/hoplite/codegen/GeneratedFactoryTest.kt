package com.sksamuel.hoplite.codegen

import com.sksamuel.hoplite.ConfigAlias
import com.sksamuel.hoplite.ConfigException
import com.sksamuel.hoplite.ConfigLoaderBuilder
import com.sksamuel.hoplite.ConfigParameter
import com.sksamuel.hoplite.ParameterMapper
import com.sksamuel.hoplite.addMapSource
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.reflect.KClass
import kotlin.reflect.KFunction
import kotlin.reflect.KParameter
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

enum class Level { LOW, HIGH }

@JvmInline
value class Port(val value: Int)

data class Leaf(val name: String, val size: Int = 7)

data class WithDefaults(
  val a: Int,
  val b: Int = a + 1, // refers to an earlier parameter
  val c: String = "c-" + b, // refers to a defaulted parameter
  val d: List<String> = listOf("x", "y").map { it.uppercase() }, // lambda in a default
  val e: Leaf = Leaf("default-leaf"),
  val f: String? = null,
)

data class Aliased(@ConfigAlias("alt") @ConfigAlias("other") val primary: String)

data class PrivateCtor private constructor(val x: Int, val y: Int = 2) // reflection cannot call it, so no factory

data class InternalCtor internal constructor(val x: Int, val y: Int = secret()) {
  private companion object {
    fun secret() = 2 // a default that only code inside the class can call
  }
}

data class Validated(val port: Int) {
  init {
    require(port > 0) { "port must be positive" }
  }
}

data class Wrapper(val value: String)

sealed class Shape {
  data class Circle(val radius: Int) : Shape()
  data class Rect(val w: Int, val h: Int) : Shape()
}

data class Generic<T>(val item: T) // not supported by the plugin (nor by reflective binding)

data class TwoConstructors(val a: Int, val b: Int) { // not supported by the plugin, bound reflectively
  constructor(a: Int) : this(a, 99)
}

@HopliteConfig
data class Root(
  val name: String,
  val level: Level,
  val timeout: Duration,
  val port: Port,
  val leaf: Leaf,
  val maybeLeaf: Leaf?,
  val leaves: List<Leaf>,
  val leafMap: Map<String, Leaf>,
  val defaults: WithDefaults,
  val aliased: Aliased,
  val internalCtor: InternalCtor,
  val wrapper: Wrapper,
  val shape: Shape,
  val two: TwoConstructors,
  val camelCaseName: String,
  val optional: String = "fallback",
)

@HopliteConfig
data class ValidatedRoot(val validated: Validated)

@HopliteConfig
data class MissingRoot(val leaf: Leaf, val count: Int)

data class NotAnnotated(val leaf: Leaf)

@Target(AnnotationTarget.TYPE)
annotation class Masked

@HopliteConfig
data class AnnotatedTypes(val plain: String, val masked: @Masked String, val list: List<@Masked String>)

class GeneratedFactoryTest : FunSpec({

  val props = mapOf<String, Any>(
    "name" to "hoplite",
    "level" to "HIGH",
    "timeout" to "5s",
    "port" to "8080",
    "leaf.name" to "leaf1",
    "leaves" to listOf(mapOf("name" to "l0"), mapOf("name" to "l1", "size" to "3")),
    "leafMap.k.name" to "mapped",
    "defaults.a" to "10",
    "aliased.alt" to "via-alias",
    "internalCtor.x" to "1",
    "wrapper" to "wrapped", // single `value` parameter bound from a primitive
    "shape.radius" to "4",
    "two.a" to "6",
    "camel-case-name" to "kebab",
  )

  fun loader(map: Map<String, Any> = props) = ConfigLoaderBuilder.default()
    .addMapSource(map)

  /** Runs [block] with generated factories switched on or off. */
  fun <T> generated(enabled: Boolean, block: () -> T): T {
    val before = GeneratedFactories.enabled
    GeneratedFactories.enabled = enabled
    return try {
      block()
    } finally {
      GeneratedFactories.enabled = before
    }
  }

  test("factories are generated for the root and the data classes it reaches") {
    listOf(
      Root::class, Leaf::class, WithDefaults::class, Aliased::class, InternalCtor::class, Wrapper::class,
      Shape.Circle::class, Shape.Rect::class, ValidatedRoot::class, Validated::class,
    ).forEach { GeneratedFactories.find(it).shouldNotBeNull() }
  }

  test("no factory for unsupported or unreachable classes") {
    listOf(Generic::class, TwoConstructors::class, PrivateCtor::class, NotAnnotated::class, Level::class, Port::class, String::class)
      .forEach { GeneratedFactories.find(it).shouldBeNull() }
  }

  test("generated and reflective binding produce the same config") {
    val viaGenerated = generated(true) { loader().build().loadConfigOrThrow<Root>() }
    val viaReflection = generated(false) { loader().build().loadConfigOrThrow<Root>() }
    viaGenerated shouldBe viaReflection
    viaGenerated shouldBe Root(
      name = "hoplite",
      level = Level.HIGH,
      timeout = 5.seconds,
      port = Port(8080),
      leaf = Leaf("leaf1", 7),
      maybeLeaf = null,
      leaves = listOf(Leaf("l0", 7), Leaf("l1", 3)),
      leafMap = mapOf("k" to Leaf("mapped", 7)),
      defaults = WithDefaults(a = 10, b = 11, c = "c-11", d = listOf("X", "Y"), e = Leaf("default-leaf", 7), f = null),
      aliased = Aliased("via-alias"),
      internalCtor = InternalCtor(1, 2),
      wrapper = Wrapper("wrapped"),
      shape = Shape.Circle(4),
      two = TwoConstructors(6),
      camelCaseName = "kebab",
      optional = "fallback",
    )
  }

  test("explicit values override defaults") {
    val map = props + mapOf("defaults.b" to "20", "defaults.f" to "set", "optional" to "given", "maybeLeaf.name" to "m")
    val config = generated(true) { loader(map).build().loadConfigOrThrow<Root>() }
    config.defaults shouldBe WithDefaults(a = 10, b = 20, c = "c-20", d = listOf("X", "Y"), e = Leaf("default-leaf", 7), f = "set")
    config.optional shouldBe "given"
    config.maybeLeaf shouldBe Leaf("m", 7)
    config shouldBe generated(false) { loader(map).build().loadConfigOrThrow<Root>() }
  }

  test("strict mode sees the same used paths") {
    val map = props + mapOf("leaf.unknown" to "x")
    val a = shouldThrow<ConfigException> { generated(true) { loader(map).strict().build().loadConfigOrThrow<Root>() } }
    val b = shouldThrow<ConfigException> { generated(false) { loader(map).strict().build().loadConfigOrThrow<Root>() } }
    a.message shouldBe b.message
    a.message shouldContain "leaf.unknown"
    // and nothing is reported as unused when everything is used
    generated(true) { loader().strict().build().loadConfigOrThrow<Root>() }
  }

  test("missing and invalid values give the same errors as reflection") {
    val map = mapOf<String, Any>("leaf.size" to "not-a-number")
    val a = shouldThrow<ConfigException> { generated(true) { loader(map).build().loadConfigOrThrow<MissingRoot>() } }
    val b = shouldThrow<ConfigException> { generated(false) { loader(map).build().loadConfigOrThrow<MissingRoot>() } }
    a.message shouldBe b.message
    a.message shouldContain "count"
  }

  test("an exception thrown by the constructor is reported like reflection reports it") {
    val map = mapOf<String, Any>("validated.port" to "-1")
    val a = shouldThrow<ConfigException> { generated(true) { loader(map).build().loadConfigOrThrow<ValidatedRoot>() } }
    val b = shouldThrow<ConfigException> { generated(false) { loader(map).build().loadConfigOrThrow<ValidatedRoot>() } }
    a.message shouldBe b.message
    a.message shouldContain "port must be positive"
  }

  test("type annotations are kept on parameter types") {
    val factory = GeneratedFactories.find(AnnotatedTypes::class).shouldNotBeNull()
    factory.type(0).annotations shouldBe emptyList()
    factory.type(1).annotations.map { it.annotationClass } shouldBe listOf(Masked::class)
    factory.type(2).arguments[0].type!!.annotations.map { it.annotationClass } shouldBe listOf(Masked::class)
  }

  test("a parameter mapper without the reflection-free overload still applies") {
    val prefixed = object : ParameterMapper {
      override fun map(param: KParameter, constructor: KFunction<Any>, kclass: KClass<*>): Set<String> =
        setOfNotNull(param.name?.let { "x_$it" })
    }
    val map = mapOf<String, Any>("leaf.x_name" to "mapped", "count" to "1")
    val config = generated(true) { loader(map).addParameterMapper(prefixed).build().loadConfigOrThrow<MissingRoot>() }
    config shouldBe MissingRoot(Leaf("mapped", 7), 1)
  }

  test("a reflection-free parameter mapper is used") {
    val prefixed = object : ParameterMapper {
      override fun map(param: KParameter, constructor: KFunction<Any>, kclass: KClass<*>): Set<String> =
        error("the reflective overload should not be called for a generated class")
      override fun map(param: ConfigParameter, kclass: KClass<*>): Set<String> = setOf("y_" + param.name)
    }
    val map = mapOf<String, Any>("y_leaf.y_name" to "mapped", "y_count" to "1")
    val config = generated(true) { loader(map).addParameterMapper(prefixed).build().loadConfigOrThrow<MissingRoot>() }
    config shouldBe MissingRoot(Leaf("mapped", 7), 1)
  }
})
