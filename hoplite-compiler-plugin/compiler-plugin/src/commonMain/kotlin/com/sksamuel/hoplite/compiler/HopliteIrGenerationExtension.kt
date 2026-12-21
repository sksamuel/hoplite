package com.sksamuel.hoplite.compiler

import org.jetbrains.kotlin.backend.common.extensions.IrGenerationExtension
import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrDeclarationOrigin
import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
import org.jetbrains.kotlin.ir.declarations.IrParameterKind
import org.jetbrains.kotlin.ir.types.IrSimpleType
import org.jetbrains.kotlin.ir.types.IrType
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.ir.types.typeOrNull
import org.jetbrains.kotlin.ir.util.constructors
import org.jetbrains.kotlin.ir.util.fileOrNull
import org.jetbrains.kotlin.ir.util.hasAnnotation
import org.jetbrains.kotlin.ir.util.primaryConstructor
import org.jetbrains.kotlin.ir.visitors.IrVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptChildrenVoid
import org.jetbrains.kotlin.ir.IrElement

/**
 * Finds the classes annotated with `@HopliteConfig`, follows their constructor parameter types to every data
 * class declared in the module being compiled, and generates a `DataClassFactory` for each.
 *
 * @param allDataClasses treat every class in the module as if it were annotated
 */
class HopliteIrGenerationExtension(private val allDataClasses: Boolean = false) : IrGenerationExtension {

    override fun generate(moduleFragment: IrModuleFragment, pluginContext: IrPluginContext) {
        // hoplite-core is not on the classpath, so there is nothing to generate against
        val symbols = HopliteSymbols.find(pluginContext) ?: return

        val roots = mutableListOf<IrClass>()
        moduleFragment.acceptChildrenVoid(
            object : IrVisitorVoid() {
                override fun visitElement(element: IrElement) = element.acceptChildrenVoid(this)

                override fun visitClass(declaration: IrClass) {
                    if (allDataClasses || declaration.hasAnnotation(HopliteSymbols.HOPLITE_CONFIG)) roots += declaration
                    super.visitClass(declaration)
                }
            }
        )
        if (roots.isEmpty()) return

        val classes = ReachableDataClasses().apply { roots.forEach(::visitClass) }.result
        val generator = FactoryGenerator(pluginContext, symbols)
        // declare every factory before implementing any, as a factory refers to those of its nested classes
        val factories = classes.associateWith(generator::declare)
        factories.forEach { (dataClass, factory) -> generator.implement(dataClass, factory, factories) }
    }
}

/**
 * Collects the data classes a factory can be generated for, starting from the roots and following primary
 * constructor parameter types (including type arguments, so `List<Foo>` reaches `Foo`) and sealed subclasses.
 */
private class ReachableDataClasses {
    val result = LinkedHashSet<IrClass>()
    private val seen = HashSet<IrClass>()

    fun visitClass(irClass: IrClass) {
        if (!seen.add(irClass)) return
        if (irClass.modality == Modality.SEALED) irClass.sealedSubclasses.forEach { visitClass(it.owner) }
        if (!irClass.isSupported()) return
        result += irClass
        irClass.primaryConstructor!!.parameters.forEach { visitType(it.type) }
    }

    private fun visitType(type: IrType) {
        if (type !is IrSimpleType) return
        type.arguments.forEach { it.typeOrNull?.let(::visitType) }
        type.classOrNull?.owner?.let(::visitClass)
    }

    /**
     * Anything else is left to Hoplite's reflective decoders: classes from other modules (they need the plugin
     * applied to their own module), generic classes, classes with secondary constructors (the reflective
     * decoder tries each constructor in turn), objects, value classes and local or inner classes. A class whose
     * constructor is private or protected is skipped too: reflection cannot call it, and a class should not
     * bind only when the plugin is applied.
     */
    private fun IrClass.isSupported(): Boolean =
        isData &&
            kind == ClassKind.CLASS &&
            origin == IrDeclarationOrigin.DEFINED &&
            fileOrNull != null &&
            !isInner &&
            !isValue &&
            visibility != DescriptorVisibilities.LOCAL &&
            typeParameters.isEmpty() &&
            constructors.count() == 1 &&
            primaryConstructor?.let { constructor ->
                (constructor.visibility == DescriptorVisibilities.PUBLIC ||
                    constructor.visibility == DescriptorVisibilities.INTERNAL) &&
                    constructor.parameters.all { it.kind == IrParameterKind.Regular }
            } == true
}
