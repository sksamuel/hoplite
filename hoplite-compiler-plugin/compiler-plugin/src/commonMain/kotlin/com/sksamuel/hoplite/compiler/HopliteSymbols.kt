package com.sksamuel.hoplite.compiler

import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.ir.symbols.IrClassSymbol
import org.jetbrains.kotlin.ir.symbols.IrConstructorSymbol
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.util.constructors
import org.jetbrains.kotlin.ir.util.functions
import org.jetbrains.kotlin.name.CallableId
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name

/**
 * The declarations of hoplite-core and the standard library that generated code refers to.
 */
class HopliteSymbols(
    val factoryClass: IrClassSymbol,
    val factoryConstructor: IrConstructorSymbol,
    val typesFunction: IrSimpleFunctionSymbol,
    val factoriesFunction: IrSimpleFunctionSymbol,
    val createFunction: IrSimpleFunctionSymbol,
    val typeOf: IrSimpleFunctionSymbol,
) {
    companion object {
        private val CODEGEN = FqName("com.sksamuel.hoplite.codegen")
        val HOPLITE_CONFIG = ClassId(CODEGEN, Name.identifier("HopliteConfig"))
        val DATA_CLASS_FACTORY = ClassId(CODEGEN, Name.identifier("DataClassFactory"))
        val CONFIG_ALIAS = FqName("com.sksamuel.hoplite.ConfigAlias")

        /** The simple name of the generated nested class. Must match `GeneratedFactories.FACTORY_CLASS_NAME`. */
        val FACTORY_NAME = Name.identifier("\$HopliteFactory")

        fun find(context: IrPluginContext): HopliteSymbols? {
            val factory = context.referenceClass(DATA_CLASS_FACTORY) ?: return null
            fun function(name: String) = factory.functions.single { it.owner.name.asString() == name }
            return HopliteSymbols(
                factoryClass = factory,
                factoryConstructor = factory.constructors.single(),
                typesFunction = function("types"),
                factoriesFunction = function("factories"),
                createFunction = function("create"),
                typeOf = context
                    .referenceFunctions(CallableId(FqName("kotlin.reflect"), Name.identifier("typeOf")))
                    .single(),
            )
        }
    }
}
