package com.sksamuel.hoplite.codegen

import kotlin.reflect.KClass
import kotlin.reflect.KType

/**
 * Finds the [DataClassFactory] the compiler plugin generated for a class, if any.
 */
object GeneratedFactories {

  /** The simple name of the generated nested class. */
  const val FACTORY_CLASS_NAME = "\$HopliteFactory"

  /**
   * Generated factories are used unless the `hoplite.codegen.disabled` system property is `true`.
   * Exists so the reflective and generated paths can be compared on the same build.
   */
  @Volatile
  var enabled: Boolean = System.getProperty("hoplite.codegen.disabled") != "true"

  private val none = Any()

  private val cache = object : ClassValue<Any>() {
    override fun computeValue(type: Class<*>): Any = load(type) ?: none
  }

  fun find(kclass: KClass<*>): DataClassFactory? = if (enabled) find(kclass.java) else null

  fun find(type: Class<*>): DataClassFactory? = if (enabled) cache.get(type) as? DataClassFactory else null

  /** The type of a non-generic class with a generated factory, created without loading its reflection metadata. */
  fun typeOf(kclass: KClass<*>): KType? = find(kclass)?.let { GeneratedType(it.kclass, false) }

  private fun load(type: Class<*>): DataClassFactory? {
    // bootstrap classes (String, Int, List...) and non-classes can never have a generated factory
    val loader = type.classLoader ?: return null
    if (type.isPrimitive || type.isArray || type.isEnum || type.isInterface) return null
    return try {
      Class.forName(type.name + "$" + FACTORY_CLASS_NAME, true, loader)
        .getDeclaredConstructor()
        .newInstance() as? DataClassFactory
    } catch (_: ClassNotFoundException) {
      null
    }
  }
}
