package com.novelrealm.mobile.loadorder

import org.objectweb.asm.Opcodes

/** A routine the search reached, and the visit that led to it. */
private class Visit(val routine: Routine, private val from: Visit?) {
    val path: String get() = generateSequence(this) { it.from }.map { it.routine.label }.toList().reversed()
        .joinToString(" > ")
}

/**
 * Finds the values of a class that its own start reads before it sets them, through the code it calls. The search
 * follows the calls of the app's own code; a lambda, a call through an interface and the libraries stay out of it.
 */
abstract class EarlyReads(protected val code: CompiledCode, private val setting: Int, private val reading: Int) {

    /** One line per value read too early, with the calls that read it. */
    abstract fun readsTooEarly(): List<String>

    /** The routines that [step], met on the way of the start of [target], runs. */
    protected abstract fun runBy(step: Step, target: CompiledClass): List<Routine>

    /** What [start] of [target] reads too early, after [before] ran. */
    protected fun early(target: CompiledClass, start: Routine, before: List<Routine> = emptyList()): List<String> {
        val setAt = mutableMapOf<String, Int>()

        start.steps.forEachIndexed { index, step ->
            valueOf(step, target, setting)?.let { setAt.putIfAbsent(it, index) }
        }

        if (setAt.isEmpty()) return emptyList()

        val inherited = readsOf(before, target).filterKeys { it in setAt }
        val own = start.steps.flatMapIndexed { index, step ->
            readsOf(runBy(step, target), target).filterKeys { setAt.getOrDefault(it, 0) > index }.toList()
        }

        return (inherited.toList() + own).map { (value, path) -> "${target.name}.$value is read by $path" }.distinct()
    }

    private fun valueOf(step: Step, target: CompiledClass, opcode: Int): String? =
        step.member.takeIf { step.opcode == opcode && step.owner == target.name }

    /** The values of [target] that [routines] and all they run read, each with the shortest way to it. */
    private fun readsOf(routines: List<Routine>, target: CompiledClass): Map<String, String> {
        val reads = mutableMapOf<String, String>()
        val seen = routines.toMutableSet()
        val waiting = ArrayDeque(routines.map { Visit(it, null) })

        while (waiting.isNotEmpty()) {
            val visit = waiting.removeFirst()

            visit.routine.steps.forEach { step ->
                valueOf(step, target, reading)?.let { reads.putIfAbsent(it, visit.path) }
                runBy(step, target).filter(seen::add).mapTo(waiting) { Visit(it, visit) }
            }
        }

        return reads
    }
}

/** The values a class sets as it loads: the top-level ones of a file, those of an object and of a companion. */
class LoadOrder(code: CompiledCode) : EarlyReads(code, Opcodes.PUTSTATIC, Opcodes.GETSTATIC) {
    override fun readsTooEarly(): List<String> = code.all.flatMap { target ->
        target.loading?.let { early(target, it, loadingOf(target.parent, target)) }.orEmpty()
    }

    override fun runBy(step: Step, target: CompiledClass): List<Routine> {
        val loaded = if (step.opcode in FIRST_USES) loadingOf(step.owner, target) else emptyList()
        val called = if (step.call) code.routine(step.owner, step.member) else null

        return loaded + listOfNotNull(called)
    }

    /** What the first use of the class [name] runs, its parents included; [target] is loading already. */
    private fun loadingOf(name: String?, target: CompiledClass): List<Routine> =
        code.lineage(name).takeWhile { it != target }.mapNotNull { it.loading }.toList()

    private companion object {
        /** The instructions that load a class. */
        val FIRST_USES = setOf(Opcodes.GETSTATIC, Opcodes.PUTSTATIC, Opcodes.INVOKESTATIC, Opcodes.NEW)
    }
}

/** The values a constructor sets, read by what it calls first: a method that a parent calls and it overrides, say. */
class ConstructionOrder(code: CompiledCode) : EarlyReads(code, Opcodes.PUTFIELD, Opcodes.GETFIELD) {
    override fun readsTooEarly(): List<String> = code.all.flatMap { target ->
        target.constructors.filterNot { it.delegates() }.flatMap { early(target, it) }
    }

    override fun runBy(step: Step, target: CompiledClass): List<Routine> {
        if (!step.call) return emptyList()

        val overridable = step.opcode == Opcodes.INVOKEVIRTUAL &&
            code.lineage(target.name).any { it.name == step.owner }
        val owner = if (overridable) target.name else step.owner

        return listOfNotNull(code.routine(owner, step.member))
    }

    /** Whether this constructor leaves the values to another one of its class. */
    private fun Routine.delegates(): Boolean = steps.any { it.constructs && it.owner == owner }
}
