package com.sksamuel.hoplite

import com.sksamuel.hoplite.secrets.SecretTypeSecretsPolicy
import com.sksamuel.hoplite.secrets.SecretsPolicy
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlin.reflect.KType
import kotlin.reflect.typeOf

data class Issue613Api(
  val url: String,
  val token: Secret,
  val headers: Map<String, Secret>,
  val tokens: List<Secret>,
)

data class Issue613Config(val api: Issue613Api)

data class Issue613Collections(
  val linked: LinkedHashMap<String, Secret>,
  val set: Set<Secret>,
  val csv: List<Secret>,
  val csvSet: Set<Secret>,
  val nested: Map<String, List<Secret>>,
  val strings: Map<String, String>,
)

data class Issue613ArrayMap(val headers: Map<String, Secret>)

data class Issue613Token(val token: Secret)
data class Issue613DataClasses(val list: List<Issue613Token>, val map: Map<String, Issue613Token>)

sealed interface Issue613Auth
data class Issue613AuthSecrets(val tokens: List<Secret>) : Issue613Auth
data class Issue613AuthString(val tokens: String) : Issue613Auth
data class Issue613Sealed(val auth: Issue613Auth)

data class Issue613Pair(val pair: Pair<String, Secret>)
data class Issue613Triple(val triple: Triple<Secret, String, String>)
data class Issue613Strings(val csv: List<String>, val array: List<String>, val other: String)

data class Issue613Constructors(val token: String) {
  constructor(token: Secret, suffix: String = "!") : this(token.value + suffix)
}

data class Issue613Nullable(val token: Secret?, val headers: Map<String, Secret?>)

sealed interface Issue613InvalidAuth
data class Issue613InvalidAuthToken(val token: Secret, val port: Int) : Issue613InvalidAuth {
  init {
    require(port > 0)
  }
}
data class Issue613Invalid(val auth: Issue613InvalidAuth)

data class Issue613Creds(val token: Secret)
sealed interface Issue613NestedAuth
data class Issue613NestedAuthCreds(val creds: Issue613Creds, val port: Int) : Issue613NestedAuth
data class Issue613Nested(val auth: Issue613NestedAuth)

data class Issue613InvalidConstructors(val name: String, val port: Int) {
  constructor(creds: Issue613Creds, port: Int) : this(creds.token.value, port)
}

sealed interface Issue613RejectedAuth
data class Issue613RejectedAnonymous(val url: String) : Issue613RejectedAuth
data class Issue613RejectedCreds(val url: String, val creds: Issue613Creds, val port: Int) : Issue613RejectedAuth
data class Issue613Rejected(val auth: Issue613RejectedAuth)

data class Issue613Throwing(val creds: Issue613Creds, val name: Int) {
  init {
    require(name < 0)
  }

  constructor(name: Int) : this(Issue613Creds(Secret("a")), name)
}

data class Issue613PlainConstructor(val token: Secret) {
  constructor(token: String) : this(Secret(token))
}

sealed interface Issue613OverlapAuth
data class Issue613OverlapAuthCreds(val creds: Issue613Creds, val port: Int) : Issue613OverlapAuth
data class Issue613OverlapAuthMap(val creds: Map<String, String>, val port: Int) : Issue613OverlapAuth
data class Issue613Overlap(val auth: Issue613OverlapAuth)

@Target(AnnotationTarget.TYPE)
annotation class Issue613Masked

sealed interface Issue613AnnotatedAuth
// the subtypes are tried sorted by name, so the annotated type is neither the first nor the last one recorded
data class Issue613AnnotatedBasic(val token: String, val port: Int) : Issue613AnnotatedAuth
data class Issue613AnnotatedPlain(val token: String, val port: Int) : Issue613AnnotatedAuth
data class Issue613AnnotatedMasked(val token: @Issue613Masked String, val name: String) : Issue613AnnotatedAuth
data class Issue613Annotated(val auth: Issue613AnnotatedAuth)

sealed interface Issue613AnnotatedListAuth
data class Issue613AnnotatedListBasic(val tokens: List<String>, val port: Int) : Issue613AnnotatedListAuth
data class Issue613AnnotatedListPlain(val tokens: List<String>, val port: Int) : Issue613AnnotatedListAuth
data class Issue613AnnotatedListMasked(val tokens: List<@Issue613Masked String>, val name: String) :
  Issue613AnnotatedListAuth
data class Issue613AnnotatedList(val auth: Issue613AnnotatedListAuth)

@OptIn(ExperimentalHoplite::class)
class Issue613Test : FunSpec({

  // gh-613: the collection decoders did not record the type of the elements they decoded, so map entries were
  // reported as unused, and type based secrets policies did not mask Map<_, Secret> or List<Secret> values.
  fun report(
    source: PropertySource,
    policy: SecretsPolicy,
    strict: Boolean = true,
    load: ConfigLoader.() -> Unit,
  ): String {
    val out = StringBuilder()
    ConfigLoaderBuilder.defaultWithoutPropertySources()
      .addPropertySource(source)
      .withSecretsPolicy(policy)
      .withReport()
      .withReportPrintFn { out.append(it) }
      .let { if (strict) it.strict() else it }
      .build()
      .load()
    return out.toString()
  }

  test("map and list of secrets are masked and map entries are not unused") {
    val source = PropertySource.map(
      mapOf(
        "api" to mapOf(
          "url" to "https://api.example",
          "token" to "token-secret",
          "headers" to mapOf("auth" to "header-secret"),
          "tokens" to listOf("list-secret-1", "list-secret-2"),
        )
      )
    )
    val out = report(source, SecretTypeSecretsPolicy) {
      loadConfigOrThrow<Issue613Config>().api.headers["auth"]?.value shouldBe "header-secret"
    }
    out shouldContain "Unused keys: none"
    out shouldContain "hea*****"
    out shouldNotContain "header-secret"
    out shouldNotContain "list-secret"
    out shouldContain "https://api.example"
  }

  test("linked hash map, set, comma separated list and nested collections of secrets are masked") {
    val source = PropertySource.map(
      mapOf(
        "linked" to mapOf("a" to "linked-secret"),
        "set" to listOf("set-secret-1", "set-secret-2"),
        "csv" to "csv-secret-1,csv-secret-2",
        "csvSet" to "csvset-secret-1,csvset-secret-2",
        "nested" to mapOf("a" to listOf("nested-secret-1", "nested-secret-2")),
        "strings" to mapOf("b" to "plain-value"),
      )
    )
    val out = report(source, SecretTypeSecretsPolicy) { loadConfigOrThrow<Issue613Collections>() }
    out shouldContain "Unused keys: none"
    out shouldNotContain "linked-secret"
    out shouldNotContain "set-secret"
    out shouldNotContain "csv-secret"
    out shouldNotContain "csvset-secret"
    out shouldNotContain "nested-secret"
    out shouldContain "plain-value"
  }

  test("array form of a map is not unused and its secret values are masked") {
    val source = PropertySource.map(
      mapOf("headers" to listOf(mapOf("key" to "auth", "value" to "header-secret")))
    )
    val out = report(source, SecretTypeSecretsPolicy) {
      loadConfigOrThrow<Issue613ArrayMap>().headers["auth"]?.value shouldBe "header-secret"
    }
    out shouldContain "Unused keys: none"
    out shouldNotContain "header-secret"
    out shouldContain "auth"
  }

  test("collections of data classes are still reported with the field types") {
    val source = PropertySource.map(
      mapOf(
        "list" to listOf(mapOf("token" to "list-secret")),
        "map" to mapOf("a" to mapOf("token" to "map-secret")),
      )
    )
    val out = report(source, SecretTypeSecretsPolicy) { loadConfigOrThrow<Issue613DataClasses>() }
    out shouldContain "Unused keys: none"
    out shouldNotContain "list-secret"
    out shouldNotContain "map-secret"
  }

  test("secrets of the sealed subtype that was picked are masked") {
    val source = PropertySource.map(mapOf("auth" to mapOf("tokens" to "sealed-secret-1,sealed-secret-2")))
    val out = report(source, SecretTypeSecretsPolicy) {
      loadConfigOrThrow<Issue613Sealed>().auth::class shouldBe Issue613AuthSecrets::class
    }
    out shouldNotContain "sealed-secret"
  }

  test("secrets of the constructor that was picked are masked") {
    val source = PropertySource.map(mapOf("token" to "ctor-secret"))
    val out = report(source, SecretTypeSecretsPolicy) {
      loadConfigOrThrow<Issue613Constructors>().token shouldBe "ctor-secret!"
    }
    out shouldNotContain "ctor-secret"
  }

  test("comma separated triple with a secret element is masked") {
    val source = PropertySource.map(mapOf("triple" to "triple-secret,a,b"))
    val out = report(source, SecretTypeSecretsPolicy) {
      loadConfigOrThrow<Issue613Triple>().triple.first.value shouldBe "triple-secret"
    }
    out shouldNotContain "triple-secret"
  }

  test("a policy on the collection type still sees it") {
    val listType = typeOf<List<String>>()
    val policy = object : SecretsPolicy {
      override fun isSecret(node: Node, type: KType?): Boolean = type == listType
    }
    val source = PropertySource.map(
      mapOf("csv" to "csv-secret-1,csv-secret-2", "array" to listOf("array-secret"), "other" to "plain-value")
    )
    val out = report(source, policy) { loadConfigOrThrow<Issue613Strings>() }
    out shouldNotContain "csv-secret"
    out shouldNotContain "array-secret"
    out shouldContain "plain-value"
  }

  test("pair with a secret element is masked") {
    val source = PropertySource.map(mapOf("pair" to listOf("pair-plain", "pair-secret")))
    val out = report(source, SecretTypeSecretsPolicy) {
      loadConfigOrThrow<Issue613Pair>().pair.second.value shouldBe "pair-secret"
    }
    out shouldContain "Unused keys: none"
    out shouldNotContain "pair-secret"
  }

  test("nullable secrets are masked") {
    val source = PropertySource.map(
      mapOf("token" to "nullable-secret", "headers" to mapOf("a" to "nullable-map-secret"))
    )
    val out = report(source, SecretTypeSecretsPolicy) { loadConfigOrThrow<Issue613Nullable>() }
    out shouldContain "Unused keys: none"
    out shouldNotContain "nullable-secret"
    out shouldNotContain "nullable-map-secret"
  }

  test("secrets are masked when a sealed subtype rejects its arguments") {
    val source = PropertySource.map(mapOf("auth" to mapOf("token" to "sealed-secret", "port" to -1)))
    val out = report(source, SecretTypeSecretsPolicy, strict = false) {
      loadConfig<Issue613Invalid>().isInvalid() shouldBe true
    }
    out shouldContain "sea*****"
    out shouldNotContain "sealed-secret"
  }

  test("nested secrets are masked when no sealed subtype can be decoded") {
    val source = PropertySource.map(
      mapOf("auth" to mapOf("creds" to mapOf("token" to "nested-secret"), "port" to "abc"))
    )
    val out = report(source, SecretTypeSecretsPolicy, strict = false) {
      loadConfig<Issue613Nested>().isInvalid() shouldBe true
    }
    out shouldContain "nes*****"
    out shouldNotContain "nested-secret"
  }

  test("nested secrets are masked when no constructor can be used") {
    val source = PropertySource.map(mapOf("creds" to mapOf("token" to "ctor-secret"), "port" to "abc"))
    val out = report(source, SecretTypeSecretsPolicy, strict = false) {
      loadConfig<Issue613InvalidConstructors>().isInvalid() shouldBe true
    }
    out shouldContain "cto*****"
    out shouldNotContain "ctor-secret"
  }

  test("secrets of a sealed subtype that was not picked are masked") {
    val source = PropertySource.map(
      mapOf("auth" to mapOf("url" to "u", "creds" to mapOf("token" to "rejected-secret"), "port" to "abc"))
    )
    val out = report(source, SecretTypeSecretsPolicy, strict = false) {
      loadConfigOrThrow<Issue613Rejected>().auth shouldBe Issue613RejectedAnonymous("u")
    }
    out shouldContain "rej*****"
    out shouldNotContain "rejected-secret"
  }

  test("secrets are masked when the chosen constructor throws") {
    val source = PropertySource.map(mapOf("name" to 1, "creds" to mapOf("token" to "throwing-secret")))
    val out = report(source, SecretTypeSecretsPolicy, strict = false) {
      loadConfig<Issue613Throwing>().isInvalid() shouldBe true
    }
    out shouldContain "thr*****"
    out shouldNotContain "throwing-secret"
  }

  test("a secret property is masked when a constructor takes a plain string") {
    val source = PropertySource.map(mapOf("token" to "plain-secret"))
    val out = report(source, SecretTypeSecretsPolicy, strict = false) {
      loadConfigOrThrow<Issue613PlainConstructor>().token.value shouldBe "plain-secret"
    }
    out shouldContain "pla*****"
    out shouldNotContain "plain-secret"
  }

  test("a map of strings does not unmask a secret at the same path") {
    val source = PropertySource.map(mapOf("auth" to mapOf("creds" to mapOf("token" to "map-secret"), "port" to "abc")))
    val out = report(source, SecretTypeSecretsPolicy, strict = false) {
      loadConfig<Issue613Overlap>().isInvalid() shouldBe true
    }
    out shouldContain "map*****"
    out shouldNotContain "map-secret"
  }

  test("a policy on type annotations sees every type a value was decoded to") {
    val policy = object : SecretsPolicy {
      override fun isSecret(node: Node, type: KType?): Boolean =
        type?.annotations.orEmpty().any { it is Issue613Masked }
    }
    val source = PropertySource.map(mapOf("auth" to mapOf("token" to "annotated-secret", "name" to "n", "port" to 1)))
    val out = report(source, policy, strict = false) {
      loadConfigOrThrow<Issue613Annotated>()
    }
    out shouldContain "ann*****"
    out shouldNotContain "annotated-secret"
  }

  test("a policy on the annotations of type arguments sees every type a value was decoded to") {
    fun KType.masked(): Boolean =
      annotations.any { it is Issue613Masked } || arguments.any { it.type?.masked() == true }
    val policy = object : SecretsPolicy {
      override fun isSecret(node: Node, type: KType?): Boolean = type?.masked() == true
    }
    val source = PropertySource.map(
      mapOf("auth" to mapOf("tokens" to "list-annotated-secret", "name" to "n", "port" to 1))
    )
    val out = report(source, policy, strict = false) {
      loadConfigOrThrow<Issue613AnnotatedList>()
    }
    out shouldContain "lis*****"
    out shouldNotContain "list-annotated-secret"
  }
})
