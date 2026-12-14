package com.waveloom.studio.core.model

/**
 * Immutable snapshot history stack supporting discrete actions and coalesced
 * slider/gesture transactions so continuous drags produce a single Undo step.
 */
class HistoryManager(
    private val maxDepth: Int = 60
) {
    private val undoStack = ArrayDeque<ProjectState>()
    private val redoStack = ArrayDeque<ProjectState>()
    private var transactionStartSnapshot: ProjectState? = null

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun clear() {
        undoStack.clear()
        redoStack.clear()
        transactionStartSnapshot = null
    }

    fun recordDiscreteChange(previousState: ProjectState, newState: ProjectState) {
        if (previousState == newState) return
        transactionStartSnapshot = null
        pushUndo(previousState)
        redoStack.clear()
    }

    fun beginTransaction(currentState: ProjectState) {
        if (transactionStartSnapshot == null) {
            transactionStartSnapshot = currentState
        }
    }

    fun commitTransaction(finalState: ProjectState) {
        val start = transactionStartSnapshot ?: return
        transactionStartSnapshot = null
        if (start != finalState) {
            pushUndo(start)
            redoStack.clear()
        }
    }

    fun undo(currentState: ProjectState): ProjectState? {
        transactionStartSnapshot = null
        if (undoStack.isEmpty()) return null
        val previous = undoStack.removeLast()
        redoStack.addLast(currentState)
        return previous
    }

    fun redo(currentState: ProjectState): ProjectState? {
        transactionStartSnapshot = null
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        pushUndo(currentState)
        return next
    }

    private fun pushUndo(state: ProjectState) {
        if (undoStack.size >= maxDepth) {
            undoStack.removeFirst()
        }
        undoStack.addLast(state)
    }
}
