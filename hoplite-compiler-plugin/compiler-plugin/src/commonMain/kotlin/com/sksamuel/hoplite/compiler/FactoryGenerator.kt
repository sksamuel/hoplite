package com.sksamuel.hoplite.compiler

import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.backend.common.lower.DeclarationIrBuilder
import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.ir.UNDEFINED_OFFSET
import org.jetbrains.kotlin.ir.builders.IrBuilderWithScope
import org.jetbrains.kotlin.ir.builders.declarations.addConstructor
import org.jetbrains.kotlin.ir.builders.declarations.addFunction
import org.jetbrains.kotlin.ir.builders.declarations.addValueParameter
import org.jetbrains.kotlin.ir.builders.declarations.buildClass
import org.jetbrains.kotlin.ir.builders.irAs
import org.jetbrains.kotlin.ir.builders.irBlockBody
import org.jetbrains.kotlin.ir.builders.irCall
import org.jetbrains.kotlin.ir.builders.irCallConstructor
import org.jetbrains.kotlin.ir.builders.irDelegatingConstructorCall
import org.jetbrains.kotlin.ir.builders.irGet
import org.jetbrains.kotlin.ir.builders.irIfThenElse
import org.jetbrains.kotlin.ir.builders.irInt
import org.jetbrains.kotlin.ir.builders.irNull
import org.jetbrains.kotlin.ir.builders.irReturn
import org.jetbrains.kotlin.ir.builders.irString
import org.jetbrains.kotlin.ir.builders.irTemporary
import org.jetbrains.kotlin.ir.builders.irVararg
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrConstructor
import org.jetbrains.kotlin.ir.declarations.IrFunction
import org.jetbrains.kotlin.ir.declarations.IrValueParameter
import org.jetbrains.kotlin.ir.declarations.IrVariable
import org.jetbrains.kotlin.ir.expressions.IrConst
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.expressions.IrGetValue
import org.jetbrains.kotlin.ir.expressions.impl.IrClassReferenceImpl
import org.jetbrains.kotlin.ir.expressions.impl.IrInstanceInitializerCallImpl
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.symbols.IrValueSymbol
import org.jetbrains.kotlin.ir.types.IrSimpleType
import org.jetbrains.kotlin.ir.types.IrType
import org.jetbrains.kotlin.ir.types.IrTypeSystemContextImpl
import org.jetbrains.kotlin.ir.types.classFqName
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.ir.types.defaultType
import org.jetbrains.kotlin.ir.types.isMarkedNullable
import org.jetbrains.kotlin.ir.types.makeNullable
import org.jetbrains.kotlin.ir.types.typeOrNull
import org.jetbrains.kotlin.ir.types.typeWith
import org.jetbrains.kotlin.ir.util.addChild
import org.jetbrains.kotlin.ir.util.addFakeOverrides
import org.jetbrains.kotlin.ir.util.createThisReceiverParameter
import org.jetbrains.kotlin.ir.util.deepCopyWithSymbols
import org.jetbrains.kotlin.ir.util.defaultType
import org.jetbrains.kotlin.ir.util.functions
import org.jetbrains.kotlin.ir.util.primaryConstructor
import org.jetbrains.kotlin.ir.visitors.IrElementTransformerVoid

/**
 * Generates, nested inside a data class `Foo(val a: String, val b: Bar, val c: Int = 1)`, the equivalent of
 *
 * ```
 * class `$HopliteFactory` : DataClassFactory(Foo::class, "a,b,c", "001") {
 *   override fun types(): Array<KType?> = arrayOf(typeOf<String>(), null, typeOf<Int>())
 *   override fun factories(): Array<DataClassFactory?> = arrayOf(null, Bar.`$HopliteFactory`(), null)
 *   override fun create(args: Array<Any?>, present: BooleanArray): Any {
 *     val a = args[0] as String
 *     val b = args[1] as Bar
 *     val c = if (present[2]) args[2] as Int else 1
 *     return Foo(a, b, c)
 *   }
 * }
 * ```
 *
 * The default value expressions are copied from the constructor, so a parameter left out of the config gets its
 * Kotlin default without `callBy` or the synthetic `$default` constructor. Being nested, the factory can reach
 * anything private to the data class that the defaults refer to.
 */
class FactoryGenerator(private val context: IrPluginContext, private val symbols: HopliteSymbols) {

    private val irBuiltIns = context.irBuiltIns
    private val anyN = irBuiltIns.anyNType
    private val kTypeN = irBuiltIns.kTypeClass.defaultType.makeNullable()
    private val factoryN = symbols.factoryClass.defaultType.makeNullable()
    private val arrayGet = irBuiltIns.arrayClass.functions.single { it.owner.name.asString() == "get" }
    private val booleanArrayGet = irBuiltIns.booleanArray.functions.single { it.owner.name.asString() == "get" }

    /** Adds the empty factory class and its constructor to [dataClass]. */
    fun declare(dataClass: IrClass): IrConstructor {
        val factory =
            context.irFactory.buildClass {
                name = HopliteSymbols.FACTORY_NAME
                kind = ClassKind.CLASS
                modality = Modality.FINAL
                visibility = DescriptorVisibilities.PUBLIC
            }
        dataClass.addChild(factory)
        factory.superTypes = listOf(symbols.factoryClass.defaultType)
        factory.createThisReceiverParameter()
        return factory.addConstructor {
            isPrimary = true
            visibility = DescriptorVisibilities.PUBLIC
        }
    }

    fun implement(dataClass: IrClass, constructor: IrConstructor, factories: Map<IrClass, IrConstructor>) {
        val factory = constructor.parent as IrClass
        val target = dataClass.primaryConstructor!!
        val params = target.parameters

        constructor.body =
            builder(constructor).irBlockBody {
                +irDelegatingConstructorCall(symbols.factoryConstructor.owner).apply {
                    arguments[0] =
                        IrClassReferenceImpl(
                            UNDEFINED_OFFSET,
                            UNDEFINED_OFFSET,
                            irBuiltIns.kClassClass.typeWith(dataClass.defaultType),
                            dataClass.symbol,
                            dataClass.defaultType,
                        )
                    arguments[1] = irString(params.joinToString(",") { it.nameAndAliases() })
                    arguments[2] = irString(params.joinToString("") { it.flags() })
                }
                +IrInstanceInitializerCallImpl(
                    UNDEFINED_OFFSET,
                    UNDEFINED_OFFSET,
                    factory.symbol,
                    irBuiltIns.unitType,
                )
            }

        // the factory of each parameter whose type is a data class we are generating for
        val nested = params.map { factories[(it.type as? IrSimpleType)?.classOrNull?.owner] }

        factory.override(symbols.typesFunction, irBuiltIns.arrayClass.typeWith(kTypeN)) {
            arrayOf(kTypeN, params.mapIndexed { i, param ->
                // no typeOf for a class with a factory: creating its KType would load its reflection metadata.
                // nor for an annotated type, as typeOf drops type annotations: the runtime reads that one reflectively
                if (nested[i] != null || param.type.hasAnnotations()) irNull()
                else irCall(symbols.typeOf, irBuiltIns.kTypeClass.defaultType).apply { typeArguments[0] = param.type }
            })
        }

        factory.override(symbols.factoriesFunction, irBuiltIns.arrayClass.typeWith(factoryN)) {
            arrayOf(factoryN, nested.map { if (it == null) irNull() else irCallConstructor(it.symbol, emptyList()) })
        }

        val create =
            factory.addFunction("create", irBuiltIns.anyType).apply {
                overriddenSymbols = listOf(symbols.createFunction)
            }
        val args = create.addValueParameter("args", irBuiltIns.arrayClass.typeWith(anyN))
        val present = create.addValueParameter("present", irBuiltIns.booleanArray.defaultType)
        create.body =
            builder(create).irBlockBody {
                val locals = HashMap<IrValueSymbol, IrVariable>()
                params.forEachIndexed { i, param ->
                    val given =
                        irAs(
                            irCall(arrayGet).apply {
                                arguments[0] = irGet(args)
                                arguments[1] = irInt(i)
                            },
                            param.type,
                        )
                    val default = param.defaultValue
                    val value =
                        if (default == null) given
                        else
                            irIfThenElse(
                                param.type,
                                irCall(booleanArrayGet).apply {
                                    arguments[0] = irGet(present)
                                    arguments[1] = irInt(i)
                                },
                                given,
                                default.expression.copyInto(create, locals),
                            )
                    locals[param.symbol] = irTemporary(value, nameHint = param.name.asString(), irType = param.type)
                }
                +irReturn(
                    irCallConstructor(target.symbol, emptyList()).apply {
                        params.forEachIndexed { i, param -> arguments[i] = irGet(locals.getValue(param.symbol)) }
                    }
                )
            }

        factory.addFakeOverrides(IrTypeSystemContextImpl(irBuiltIns))
    }

    private fun builder(function: IrFunction) = DeclarationIrBuilder(context, function.symbol)

    /** Adds an override of the no-arg function [overridden] whose body returns the expression built by [body]. */
    private fun IrClass.override(
        overridden: IrSimpleFunctionSymbol,
        returnType: IrType,
        body: IrBuilderWithScope.() -> IrExpression,
    ) {
        val function =
            addFunction(
                    overridden.owner.name.asString(),
                    returnType,
                    visibility = overridden.owner.visibility,
                )
                .apply { overriddenSymbols = listOf(overridden) }
        function.body = builder(function).irBlockBody { +irReturn(body()) }
    }

    private fun IrBuilderWithScope.arrayOf(elementType: IrType, elements: List<IrExpression>): IrExpression =
        irCall(irBuiltIns.arrayOf, irBuiltIns.arrayClass.typeWith(elementType)).apply {
            typeArguments[0] = elementType
            arguments[0] = irVararg(elementType, elements)
        }

    /**
     * Copies a default value expression into [function], replacing references to earlier constructor
     * parameters (`class Foo(val a: Int, val b: Int = a + 1)`) with the locals holding their values.
     */
    private fun IrExpression.copyInto(function: IrFunction, locals: Map<IrValueSymbol, IrVariable>): IrExpression =
        deepCopyWithSymbols(function)
            .transform(
                object : IrElementTransformerVoid() {
                    override fun visitGetValue(expression: IrGetValue): IrExpression {
                        val local = locals[expression.symbol] ?: return super.visitGetValue(expression)
                        return builder(function).irGet(local)
                    }
                },
                null,
            )

    /** `name`, followed by `|alias` for each `@ConfigAlias` on the parameter. */
    private fun IrValueParameter.nameAndAliases(): String {
        val aliases =
            annotations
                .filter { it.type.classFqName == HopliteSymbols.CONFIG_ALIAS }
                .mapNotNull { (it.arguments[0] as? IrConst)?.value as? String }
        return (listOf(name.asString()) + aliases).joinToString("|")
    }

    /** `'0' + bits`: bit 1 = has a default value, bit 2 = nullable, bit 4 = the type carries annotations. */
    private fun IrValueParameter.flags(): String {
        val bits =
            (if (defaultValue != null) 1 else 0) or
                (if (type.isMarkedNullable()) 2 else 0) or
                (if (type.hasAnnotations()) 4 else 0)
        return ('0' + bits).toString()
    }

    /** True if this type or any of its type arguments is annotated, as in `@Masked String` or `List<@Masked String>`. */
    private fun IrType.hasAnnotations(): Boolean =
        annotations.isNotEmpty() ||
            (this as? IrSimpleType)?.arguments?.any { it.typeOrNull?.hasAnnotations() == true } == true
}
