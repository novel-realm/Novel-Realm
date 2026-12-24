package com.novelrealm.mobile.loadorder

import java.io.File
import java.util.zip.ZipFile
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

private const val LOADING = "<clinit>()V"
private const val CONSTRUCTOR = "<init>("
private const val OUR_CODE = "com/novelrealm/"

/** One instruction that touches our code: [member] of [owner] read, set or called, or an [owner] made. */
class Step(val opcode: Int, val owner: String, val member: String) {
    val call: Boolean get() = opcode in Opcodes.INVOKEVIRTUAL..Opcodes.INVOKEINTERFACE

    val constructs: Boolean get() = call && member.startsWith(CONSTRUCTOR)
}

/** One method as it was compiled: the class [owner] that declares it, and its [steps] in our code. */
class Routine(val owner: String, private val name: String, val steps: List<Step>) {
    val label: String get() = "${owner.substringAfterLast('/')}.$name"
}

/** One compiled class. [loading] is what runs once, when something first touches the class; most have none. */
class CompiledClass(val name: String, val parent: String?, private val routines: Map<String, Routine>) {
    val loading: Routine? get() = routines[LOADING]

    val constructors: List<Routine> get() = routines.filterKeys { it.startsWith(CONSTRUCTOR) }.values.toList()

    fun routine(signature: String): Routine? = routines[signature]
}

/** Compiled classes, by the name the bytecode gives them, such as `com/novelrealm/mobile/MainActivity`. */
class CompiledCode private constructor(private val classes: Map<String, CompiledClass>) {
    val all: List<CompiledClass> get() = classes.values.sortedBy { it.name }

    fun holds(name: String): Boolean = name in classes

    /** The class [name], then the classes it extends, as far as they are held here. */
    fun lineage(name: String?): Sequence<CompiledClass> = generateSequence(classes[name]) { classes[it.parent] }

    /** The method a call on [owner] runs: its own, or the one it inherits. */
    fun routine(owner: String, signature: String): Routine? =
        lineage(owner).firstNotNullOfOrNull { it.routine(signature) }

    companion object {
        /** The classes of the folder or of the jar that [sample] was loaded from. */
        fun around(sample: Class<*>): CompiledCode {
            val place = File(sample.protectionDomain!!.codeSource.location.toURI())

            return if (place.isDirectory) folder(place) else jar(place)
        }

        fun folder(place: File): CompiledCode =
            of(place.walkTopDown().filter { it.extension == "class" }.map { it.readBytes() })

        private fun jar(place: File): CompiledCode = ZipFile(place).use { zip ->
            of(zip.entries().asSequence().filter { it.name.endsWith(".class") }
                .map { entry -> zip.getInputStream(entry).use { it.readBytes() } })
        }

        private fun of(files: Sequence<ByteArray>): CompiledCode =
            CompiledCode(files.map { ClassReading().read(it) }.associateBy { it.name })
    }
}

/**
 * Keeps of a class only the steps in our code, each name once: the thousands of classes of the app, whole, do not fit
 * in the memory that the unit tests share.
 */
private class ClassReading : ClassVisitor(Opcodes.ASM9) {
    private val routines = mutableMapOf<String, Routine>()
    private lateinit var owner: String

    fun read(bytes: ByteArray): CompiledClass {
        val reader = ClassReader(bytes)
        reader.accept(this, ClassReader.SKIP_FRAMES or ClassReader.SKIP_DEBUG)

        return CompiledClass(reader.className.intern(), reader.superName?.intern(), routines.toMap())
    }

    override fun visit(version: Int, access: Int, name: String, signature: String?, superName: String?,
        interfaces: Array<out String>?) {
        owner = name.intern()
    }

    override fun visitMethod(access: Int, name: String, descriptor: String, signature: String?,
        exceptions: Array<out String>?): MethodVisitor {
        val steps = ArrayList<Step>(0)
        routines[(name + descriptor).intern()] = Routine(owner, name.intern(), steps)

        return RoutineReading(steps)
    }
}

private class RoutineReading(private val steps: MutableList<Step>) : MethodVisitor(Opcodes.ASM9) {
    override fun visitFieldInsn(opcode: Int, owner: String, name: String, descriptor: String) =
        keep(opcode, owner, name)

    override fun visitMethodInsn(opcode: Int, owner: String, name: String, descriptor: String, isInterface: Boolean) =
        keep(opcode, owner, name + descriptor)

    override fun visitTypeInsn(opcode: Int, type: String) {
        if (opcode == Opcodes.NEW) keep(opcode, type, "")
    }

    private fun keep(opcode: Int, owner: String, member: String) {
        if (owner.startsWith(OUR_CODE)) steps += Step(opcode, owner.intern(), member.intern())
    }
}
