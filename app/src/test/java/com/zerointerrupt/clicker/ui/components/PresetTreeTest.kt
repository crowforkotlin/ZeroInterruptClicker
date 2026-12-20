package com.zerointerrupt.clicker.ui.components

import com.zerointerrupt.clicker.model.ActionType
import com.zerointerrupt.clicker.model.ClickPreset
import com.zerointerrupt.clicker.model.ClickTarget
import com.zerointerrupt.clicker.model.ExecutionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetTreeTest {

    private fun preset(
        id: String,
        name: String,
        mode: ExecutionMode = ExecutionMode.CONCURRENT,
        frozen: Boolean = false,
        parentId: String = "",
        targets: List<ClickTarget> = emptyList()
    ) = ClickPreset(
        id = id,
        name = name,
        executionMode = mode,
        isFrozen = frozen,
        parentPresetId = parentId,
        targets = targets.toMutableList()
    )

    @Test
    fun explicitParentPresetId_groupsChildrenUnderParent() {
        val child = preset("c1", "Main.1", frozen = true, parentId = "main")
        val main = preset("main", "Main")
        val tree = buildPresetTree(listOf(child, main))
        assertEquals(1, tree.size)
        assertEquals("main", tree[0].preset.id)
        assertEquals(listOf("c1"), tree[0].children.map { it.id })
    }

    @Test
    fun frozenSubPresetReference_isInferredAsChildOfSequentialParent() {
        val subTarget = ClickTarget(id = 1, index = 1, x = 100f, y = 200f)
        val sub = preset("sub", "Sub", frozen = true, targets = listOf(subTarget))
        val refTarget = ClickTarget(
            id = 2, index = 2, x = 300f, y = 400f,
            actionType = ActionType.SUB_PRESET, refPresetId = "sub"
        )
        val main = preset("main", "Main", mode = ExecutionMode.SEQUENTIAL, targets = listOf(refTarget))
        val tree = buildPresetTree(listOf(sub, main))
        assertEquals(1, tree.size)
        assertEquals("main", tree[0].preset.id)
        assertEquals(listOf("sub"), tree[0].children.map { it.id })
    }

    @Test
    fun unfrozenSubPresetWithoutParentHint_staysTopLevel() {
        val sub = preset("sub", "Sub", frozen = false)
        val refTarget = ClickTarget(
            id = 1, index = 1, x = 0f, y = 0f,
            actionType = ActionType.SUB_PRESET, refPresetId = "sub"
        )
        val main = preset("main", "Main", mode = ExecutionMode.SEQUENTIAL, targets = listOf(refTarget))
        val tree = buildPresetTree(listOf(sub, main))
        assertEquals(2, tree.size)
        assertEquals(setOf("main", "sub"), tree.map { it.preset.id }.toSet())
    }

    @Test
    fun selfOrMissingParentAndCycles_areNeverDropped() {
        val self = preset("self", "Self", parentId = "self")
        val orphan = preset("orphan", "Orphan", parentId = "missing")
        val a = preset("a", "A", parentId = "b")
        val b = preset("b", "B", parentId = "a")
        val kids = buildPresetTree(listOf(self, orphan, a, b)).flatMap { node ->
            listOf(node.preset.id) + node.children.map { it.id }
        }
        assertTrue(kids.containsAll(listOf("self", "orphan", "a", "b")))
        assertEquals(4, kids.toSet().size)
    }
}
