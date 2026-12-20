package com.zerointerrupt.clicker.model

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.zerointerrupt.clicker.data.SettingsRepository
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ClickConfigStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = LinkedHashMap<String, Any?>()

        override fun getAll(): MutableMap<String, *> = LinkedHashMap(data)
        override fun getString(key: String?, defValue: String?): String? =
            (data[key] as? String) ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? MutableSet<String>) ?: defValues

        override fun getInt(key: String?, defValue: Int): Int =
            (data[key] as? Int) ?: defValue

        override fun getLong(key: String?, defValue: Long): Long =
            (data[key] as? Long) ?: defValue

        override fun getFloat(key: String?, defValue: Float): Float =
            (data[key] as? Float) ?: defValue

        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            (data[key] as? Boolean) ?: defValue

        override fun contains(key: String?): Boolean = data.containsKey(key)

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = LinkedHashMap<String, Any?>()
            private val removals = HashSet<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { if (key != null) pending[key] = values }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
            override fun remove(key: String?) = apply { if (key != null) removals += key }
            override fun clear() = apply { clearAll = true }

            override fun commit(): Boolean {
                if (clearAll) data.clear()
                removals.forEach { data.remove(it) }
                data.putAll(pending)
                return true
            }

            override fun apply() {
                commit()
            }
        }

        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    }

    private class FakeStorageContext(private val rootDir: File) : ContextWrapper(null) {
        private val prefsMap = LinkedHashMap<String, InMemorySharedPreferences>()

        override fun getFilesDir(): File = rootDir

        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
            val key = name ?: "default"
            return prefsMap.getOrPut(key) { InMemorySharedPreferences() }
        }

        override fun getApplicationContext(): Context = this
    }

    private fun newContext(): FakeStorageContext = FakeStorageContext(tempFolder.newFolder())

    @Test
    fun loadPresets_migratesLegacySharedPrefsTargetsIntoDefaultPresetFile() {
        val ctx = newContext()
        val legacyTargets = JSONArray().put(
            JSONObject().apply {
                put("id", 1)
                put("x", 540.0)
                put("y", 1200.0)
                put("normX", 0.5)
                put("normY", 0.5)
                put("intervalMs", 60L)
                put("pressMs", 25L)
                put("actionType", ActionType.TAP.code)
            }
        ).toString()

        ctx.getSharedPreferences("zero_interrupt_clicker_prefs", 0)
            .edit()
            .putString("saved_targets_json", legacyTargets)
            .apply()

        val presets = ClickConfigStore.loadPresets(ctx)
        assertEquals(1, presets.size)
        assertEquals("preset_1", presets[0].id)
        assertEquals("方案 1", presets[0].name)
        assertEquals(1, presets[0].targets.size)
        assertEquals(0.5f, presets[0].targets[0].normX, 1e-4f)
        assertTrue(File(ctx.filesDir, "presets/presets_index.json").exists())
    }

    @Test
    fun loadPresets_migratesLegacyFrozenHashPrefixAndConcurrentRepeatOne() {
        val ctx = newContext()
        val legacyPresets = JSONArray().put(
            JSONObject().apply {
                put("id", "preset_1")
                put("name", "#旧冻结子方案")
                put("executionMode", ExecutionMode.CONCURRENT.code)
                put("targets", JSONArray().put(
                    JSONObject().apply {
                        put("id", 1)
                        put("x", 100.0)
                        put("y", 200.0)
                        put("normX", 0.25)
                        put("normY", 0.5)
                        put("repeatCount", 1)
                    }
                ))
            }
        ).toString()

        ctx.getSharedPreferences("zero_interrupt_clicker_prefs", 0)
            .edit()
            .putString("saved_presets_json", legacyPresets)
            .apply()

        val presets = ClickConfigStore.loadPresets(ctx)
        assertEquals(1, presets.size)
        val migrated = presets[0]
        assertEquals("旧冻结子方案", migrated.name)
        assertTrue(migrated.isFrozen)
        // Legacy CONCURRENT repeatCount=1 must be migrated to 0 (infinite)
        assertEquals(0, migrated.targets[0].repeatCount)
    }

    @Test
    fun importPresetFromJson_remapsNormalizedCoordinatesToTargetScreen() {
        val ctx = newContext()
        val json = JSONObject().apply {
            put("name", "跨分辨率方案")
            put("executionMode", ExecutionMode.SEQUENTIAL.code)
            put("presetLoopCount", 2)
            put("targets", JSONArray().put(
                JSONObject().apply {
                    put("id", 1)
                    put("x", 540.0)
                    put("y", 1200.0)
                    put("normX", 0.5)
                    put("normY", 0.25)
                    put("actionType", ActionType.SWIPE.code)
                    put("endX", 810.0)
                    put("endY", 1800.0)
                    put("endNormX", 0.75)
                    put("endNormY", 0.5)
                    put("swipeDurationMs", 320L)
                }
            ))
        }.toString()

        val imported = ClickConfigStore.importPresetFromJson(ctx, json, screenW = 3200, screenH = 2136)
        assertNotNull(imported)
        imported!!
        assertEquals("跨分辨率方案", imported.name)
        assertEquals(ExecutionMode.SEQUENTIAL, imported.executionMode)
        assertEquals(2, imported.presetLoopCount)

        val t = imported.targets.first()
        assertEquals(0.5f * 3199f, t.x, 1f)
        assertEquals(0.25f * 2135f, t.y, 1f)
        assertEquals(0.75f * 3199f, t.endX, 1f)
        assertEquals(0.5f * 2135f, t.endY, 1f)
    }

    @Test
    fun importPresetsBatchFromJson_remapsConflictingIdsSubPresetRefsAndParentLinks() {
        val ctx = newContext()
        // Pre-populate default preset_1 so incoming preset_1 & preset_2 collide and must be remapped
        val initial = ClickConfigStore.loadPresets(ctx)
        assertEquals(1, initial.size)

        val child = ClickPreset(
            id = "preset_1",
            name = "主方案.1",
            executionMode = ExecutionMode.CONCURRENT,
            isFrozen = true,
            parentPresetId = "preset_2",
            targets = mutableListOf(
                ClickTarget(id = 1, index = 1, x = 200f, y = 400f, normX = 0.2f, normY = 0.4f)
            )
        )
        val parent = ClickPreset(
            id = "preset_2",
            name = "主方案",
            executionMode = ExecutionMode.SEQUENTIAL,
            presetLoopCount = 3,
            targets = mutableListOf(
                ClickTarget(
                    id = 1,
                    index = 1,
                    x = 500f,
                    y = 500f,
                    actionType = ActionType.SUB_PRESET,
                    refPresetId = "preset_1",
                    subDurationMs = 2500L,
                    repeatCount = 1
                )
            )
        )

        val bundleJson = ClickConfigStore.exportPresetsBundleToJson(
            presets = listOf(child, parent),
            activePresetId = "preset_2"
        )

        val imported = ClickConfigStore.importPresetsBatchFromJson(
            context = ctx,
            rawJson = bundleJson,
            screenW = 2001,
            screenH = 1001
        )
        assertEquals(2, imported.size)

        val importedChild = imported.first { it.name == "主方案.1" }
        val importedParent = imported.first { it.name == "主方案" }

        // IDs must not collide with existing preset_1 and must remap cleanly
        assertEquals("preset_2", importedChild.id)
        assertEquals("preset_3", importedParent.id)
        assertNotEquals("preset_1", importedChild.id)
        assertNotEquals(importedChild.id, importedParent.id)

        // Sub-preset reference & parent link must point to newly remapped IDs
        assertEquals(importedParent.id, importedChild.parentPresetId)
        assertEquals(importedChild.id, importedParent.targets.first().refPresetId)
        assertEquals(importedParent.id, ClickConfigStore.getActivePresetId(ctx))

        // Normalized coordinates remapped to new viewport (2001x1001)
        val childTarget = importedChild.targets.first()
        assertEquals(400f, childTarget.x, 1f)
        assertEquals(400f, childTarget.y, 1f)
        assertTrue(importedChild.isFrozen)
        assertFalse(importedParent.isFrozen)
    }

    @Test
    fun importPresetFromScript_parsesDirectivesAndGestures() {
        val ctx = newContext()
        val script = """
            # name: 测试脚本
            # mode: seq
            # loop: 2
            tap 500 1000 30 80 1
            swipe 100 200 900 200 350 50 1
        """.trimIndent()

        val imported = ClickConfigStore.importPresetFromScript(ctx, script, screenW = 1080, screenH = 2400)
        assertNotNull(imported)
        imported!!
        assertEquals("测试脚本", imported.name)
        assertEquals(ExecutionMode.SEQUENTIAL, imported.executionMode)
        assertEquals(2, imported.presetLoopCount)
        assertEquals(2, imported.targets.size)
        // Script `tap` with explicit per-step press/gap is compiled as HOLD so custom timing is preserved
        assertEquals(ActionType.HOLD, imported.targets[0].actionType)
        assertEquals(30L, imported.targets[0].pressDurationMs)
        assertEquals(80L, imported.targets[0].intervalMs)
        assertEquals(ActionType.SWIPE, imported.targets[1].actionType)
        assertEquals(350L, imported.targets[1].swipeDurationMs)
    }

    @Test
    fun presetGroups_undoSnapshotAndSpeedScalingWorkEndToEnd() {
        val ctx = newContext()
        val p1 = ClickConfigStore.loadPresets(ctx).first()
        val p2 = ClickConfigStore.createPreset(
            context = ctx,
            name = "日常刷图",
            initialTargets = listOf(
                ClickTarget(
                    id = 1,
                    index = 1,
                    x = 300f,
                    y = 600f,
                    actionType = ActionType.SWIPE,
                    endX = 800f,
                    endY = 600f,
                    swipeDurationMs = 400L,
                    intervalMs = 200L,
                    repeatCount = 1
                )
            ),
            executionMode = ExecutionMode.SEQUENTIAL,
            groupName = "日常"
        )

        // Group assignment, rename, and delete
        assertTrue(ClickConfigStore.setPresetGroup(ctx, p1.id, "日常"))
        assertEquals(2, ClickConfigStore.renamePresetGroup(ctx, "日常", "高频"))
        assertTrue(ClickConfigStore.loadPresets(ctx).all { it.groupName == "高频" })

        // Non-destructive speed scaling 2x on p2 (stored step remains 400ms/200ms, compiled playback scales to 200ms/100ms, 1x restores)
        assertTrue(ClickConfigStore.applySpeedToPreset(ctx, p2.id, 2.0f, 1080, 2400))
        val presetsAt2x = ClickConfigStore.loadPresets(ctx)
        val p2At2x = presetsAt2x.first { it.id == p2.id }
        assertEquals(2.0f, p2At2x.playbackSpeed, 1e-4f)
        assertEquals(400L, p2At2x.targets.first().swipeDurationMs)
        assertEquals(200L, p2At2x.targets.first().intervalMs)
        val compiled2x = ClickConfigStore.compileTargetsForExecution(
            presets = presetsAt2x,
            activePreset = p2At2x,
            liveOverrideTargets = null,
            executionMode = ExecutionMode.SEQUENTIAL,
            settings = ClickGlobalSettings(),
            screenW = 1080,
            screenH = 2400
        )
        assertEquals(200L, compiled2x.first().swipeDurationMs)
        assertEquals(100L, compiled2x.first().stageGapMs)

        assertTrue(ClickConfigStore.applySpeedToPreset(ctx, p2.id, 1.0f, 1080, 2400))
        val presetsAt1x = ClickConfigStore.loadPresets(ctx)
        val p2At1x = presetsAt1x.first { it.id == p2.id }
        assertEquals(1.0f, p2At1x.playbackSpeed, 1e-4f)
        val compiled1x = ClickConfigStore.compileTargetsForExecution(
            presets = presetsAt1x,
            activePreset = p2At1x,
            liveOverrideTargets = null,
            executionMode = ExecutionMode.SEQUENTIAL,
            settings = ClickGlobalSettings(),
            screenW = 1080,
            screenH = 2400
        )
        assertEquals(400L, compiled1x.first().swipeDurationMs)
        assertEquals(200L, compiled1x.first().stageGapMs)

        // Delete with snapshot & restore (undo)
        val snapshotBefore = ClickConfigStore.loadPresets(ctx).map { p ->
            p.copy(targets = p.targets.map { it.copy() }.toMutableList())
        }
        val activeBefore = ClickConfigStore.getActivePresetId(ctx)
        assertTrue(ClickConfigStore.deletePreset(ctx, p2.id))
        assertEquals(1, ClickConfigStore.loadPresets(ctx).size)

        assertTrue(ClickConfigStore.restorePresetsSnapshot(ctx, snapshotBefore, activeBefore))
        assertEquals(2, ClickConfigStore.loadPresets(ctx).size)
        assertEquals(activeBefore, ClickConfigStore.getActivePresetId(ctx))

        // Delete group resets groupName to "" without deleting presets
        assertEquals(2, ClickConfigStore.deletePresetGroup(ctx, "高频"))
        assertTrue(ClickConfigStore.loadPresets(ctx).all { it.groupName.isEmpty() })
    }

    @Test
    fun groupedPresetsAutoReorderContiguouslyAndFrozenSkipOverlayIndices() {
        val ctx = newContext()
        val p1 = ClickConfigStore.loadPresets(ctx).first()
        val p2 = ClickConfigStore.createPreset(ctx, name = "组B-1", groupName = "组B")
        val p3 = ClickConfigStore.createPreset(ctx, name = "未分组-1")
        val p4 = ClickConfigStore.createPreset(ctx, name = "组A-2", groupName = "组A")
        val p5 = ClickConfigStore.createPreset(ctx, name = "组B-2", groupName = "组B")

        // Assign p1 (at index 0) to 组A -> 组A members [p1, p4] become contiguous, 组B members [p2, p5] stay contiguous
        assertTrue(ClickConfigStore.setPresetGroup(ctx, p1.id, "组A"))
        val orderedIds = ClickConfigStore.loadPresets(ctx).map { it.id }
        assertEquals(listOf(p1.id, p4.id, p2.id, p5.id, p3.id), orderedIds)

        // Freeze 组A (p1, p4): overlay switchable count drops to 3 (p2, p5, p3)
        assertEquals(2, ClickConfigStore.applyPresetFreezeStates(ctx, setOf(p1.id, p4.id)))
        ClickConfigStore.setActivePresetId(ctx, p1.id)
        // PresetsTab can keep frozen p1 active for viewing/editing
        assertEquals(p1.id, ClickConfigStore.getActivePresetId(ctx))
        // Overlay index reports -1 (does not occupy a number) and total 3
        assertEquals(Pair(-1, 3), ClickConfigStore.getActivePresetIndexAndTotal(ctx))
        // Overlay switch jumps directly to first non-frozen preset (p2 -> index 0 of 3)
        val (idx1, total1, next1) = ClickConfigStore.switchToNextPreset(ctx)
        assertEquals(0, idx1)
        assertEquals(3, total1)
        assertEquals(p2.id, next1.id)
        val (idx2, total2, next2) = ClickConfigStore.switchToNextPreset(ctx)
        assertEquals(1, idx2)
        assertEquals(3, total2)
        assertEquals(p5.id, next2.id)
    }

    @Test
    fun tuningTierSwitch_preservesCustomValues() {
        val repo = SettingsRepository(newContext())
        repo.updateSettings(
            mutate = {
                it.copy(
                    tuningTier = ClickGlobalSettings.TIER_CUSTOM,
                    defaultIntervalMs = 100L,
                    defaultPressDurationMs = 30L,
                    customIntervalMs = 100L,
                    customPressDurationMs = 30L
                )
            }
        )
        val fast = repo.applyTuningTier(ClickGlobalSettings.TIER_FAST)
        assertEquals(ClickGlobalSettings.FAST_INTERVAL_MS, fast.defaultIntervalMs)
        assertEquals(ClickGlobalSettings.FAST_PRESS_MS, fast.defaultPressDurationMs)

        val back = repo.applyTuningTier(ClickGlobalSettings.TIER_CUSTOM)
        assertEquals(ClickGlobalSettings.TIER_CUSTOM, back.tuningTier)
        assertEquals(100L, back.defaultIntervalMs)
        assertEquals(30L, back.defaultPressDurationMs)
        assertEquals(100L, back.customIntervalMs)
        assertEquals(30L, back.customPressDurationMs)
    }

    @Test
    fun loadSettings_freshInstallUsesCustomDefaultsAndAutoLockOff() {
        val ctx = newContext()
        val settings = ClickConfigStore.loadSettings(ctx)
        assertEquals(ClickGlobalSettings.TIER_CUSTOM, settings.tuningTier)
        assertEquals(ClickTarget.DEFAULT_INTERVAL_MS, settings.defaultIntervalMs)
        assertEquals(ClickTarget.DEFAULT_PRESS_DURATION_MS, settings.defaultPressDurationMs)
        assertFalse(settings.autoLockOnStart)
    }

    @Test
    fun resetTuningDefaults_matchesFreshInstallDefaults() {
        val ctx = newContext()
        val repo = SettingsRepository(ctx)
        repo.applyTuningTier(ClickGlobalSettings.TIER_FAST)
        repo.updateSettings(
            mutate = { it.copy(autoLockOnStart = true, autoCollapseBar = true, showMacroTrajectories = false) },
            syncTapPresets = true
        )
        val reset = repo.resetTuningDefaults()
        val fresh = ClickConfigStore.loadSettings(ctx)

        assertEquals(fresh.tuningTier, reset.tuningTier)
        assertEquals(fresh.defaultIntervalMs, reset.defaultIntervalMs)
        assertEquals(fresh.defaultPressDurationMs, reset.defaultPressDurationMs)
        assertEquals(ClickGlobalSettings.TIER_CUSTOM, reset.tuningTier)
        assertEquals(ClickTarget.DEFAULT_INTERVAL_MS, reset.defaultIntervalMs)
        assertEquals(ClickTarget.DEFAULT_PRESS_DURATION_MS, reset.defaultPressDurationMs)
        assertEquals(ClickTarget.DEFAULT_INTERVAL_MS, reset.customIntervalMs)
        assertEquals(ClickTarget.DEFAULT_PRESS_DURATION_MS, reset.customPressDurationMs)
        assertFalse(reset.autoLockOnStart)
        assertFalse(reset.autoCollapseBar)
        assertTrue(reset.showMacroTrajectories)
    }

    @Test
    fun importPresetFromJson_parsesValidAndRejectsInvalid() {
        val ctx = newContext()
        val json = """{"name":"J1","executionMode":1,"presetLoopCount":2,"playbackSpeed":1.5,"groupName":"G","targets":[{"id":1,"x":100,"y":200,"actionType":0,"triggerTargetZone":false},{"id":2,"x":300,"y":400,"actionType":1,"endX":500,"endY":400,"swipeDurationMs":250}]}"""
        val p = ClickConfigStore.importPresetFromJson(ctx, json, 1080, 2400)
        assertNotNull(p)
        assertEquals("J1", p!!.name)
        assertEquals(ExecutionMode.SEQUENTIAL, p.executionMode)
        assertEquals(2, p.presetLoopCount)
        assertEquals(1.5f, p.playbackSpeed, 1e-4f)
        assertEquals("G", p.groupName)
        assertEquals(2, p.targets.size)
        assertEquals(ActionType.TAP, p.targets[0].actionType)
        assertFalse(p.targets[0].triggerTargetZone)
        assertEquals(ActionType.SWIPE, p.targets[1].actionType)
        assertEquals(500f, p.targets[1].endX, 1e-3f)
        assertEquals(p.id, ClickConfigStore.getActivePresetId(ctx))

        assertNull(ClickConfigStore.importPresetFromJson(ctx, "not json", 1080, 2400))
        assertNull(ClickConfigStore.importPresetFromJson(ctx, "   ", 1080, 2400))
    }

    @Test
    fun importPresetsBatch_remapsSubPresetReferencesAndActive() {
        val ctx = newContext()
        val bundle = """{"schema":"zerointerrupt.presets.bundle.v1","activePresetId":"old_main","presets":[{"id":"old_main","name":"M","executionMode":1,"presetLoopCount":3,"playbackSpeed":1.5,"isFrozen":false,"groupName":"G","targets":[{"id":1,"x":10,"y":20,"actionType":3,"refPresetId":"old_sub"},{"id":2,"x":30,"y":40,"actionType":0}]},{"id":"old_sub","name":"M.1","executionMode":0,"isFrozen":true,"parentPresetId":"old_main","targets":[{"id":1,"x":50,"y":60,"actionType":0}]}]}"""
        val imported = ClickConfigStore.importPresetsBatchFromJson(ctx, bundle, 1080, 2400)
        assertEquals(2, imported.size)
        val presets = ClickConfigStore.loadPresets(ctx)
        val main = presets.first { it.name == "M" }
        val sub = presets.first { it.name == "M.1" }
        assertEquals(main.id, sub.parentPresetId)
        assertTrue(sub.isFrozen)
        assertEquals(sub.id, main.targets.first { it.actionType == ActionType.SUB_PRESET }.refPresetId)
        assertEquals("G", main.groupName)
        assertEquals(3, main.presetLoopCount)
        assertEquals(1.5f, main.playbackSpeed, 1e-4f)
        assertEquals(main.id, ClickConfigStore.getActivePresetId(ctx))

        assertTrue(ClickConfigStore.importPresetsBatchFromJson(ctx, "bad json", 1080, 2400).isEmpty())
    }

    @Test
    fun exportBundle_importIntoFreshContextRoundTripsStructure() {
        val ctx = newContext()
        val sub = ClickPreset(
            id = "local_sub",
            name = "Tree.1",
            executionMode = ExecutionMode.CONCURRENT,
            isFrozen = true,
            targets = mutableListOf(ClickTarget(id = 1, index = 1, x = 10f, y = 20f))
        )
        val main = ClickPreset(
            id = "local_main",
            name = "Tree",
            executionMode = ExecutionMode.SEQUENTIAL,
            presetLoopCount = 2,
            playbackSpeed = 1.5f,
            targets = mutableListOf(
                ClickTarget(
                    id = 1, index = 1, x = 5f, y = 6f,
                    actionType = ActionType.SUB_PRESET, refPresetId = "local_sub"
                ),
                ClickTarget(id = 2, index = 2, x = 30f, y = 40f)
            )
        )
        ClickConfigStore.createPresetBatchAndActivate(ctx, listOf(sub), main)
        val bundle = ClickConfigStore.exportPresetsBundleToJson(
            ClickConfigStore.loadPresets(ctx),
            ClickConfigStore.getActivePresetId(ctx)
        )
        val ctx2 = newContext()
        val imported = ClickConfigStore.importPresetsBatchFromJson(ctx2, bundle, 1080, 2400)
        assertEquals(3, imported.size)
        val tree = ClickConfigStore.loadPresets(ctx2).first { it.name == "Tree" }
        val child = ClickConfigStore.loadPresets(ctx2).first { it.name == "Tree.1" }
        assertEquals(tree.id, child.parentPresetId)
        assertTrue(child.isFrozen)
        assertEquals(child.id, tree.targets.first { it.actionType == ActionType.SUB_PRESET }.refPresetId)
        assertEquals(2, tree.presetLoopCount)
        assertEquals(1.5f, tree.playbackSpeed, 1e-4f)
        assertEquals(tree.id, ClickConfigStore.getActivePresetId(ctx2))
    }

    @Test
    fun importPresetFromScript_parsesTemplateAndCustomLines() {
        val ctx = newContext()
        val template = ClickConfigStore.importPresetFromScript(
            ctx, ClickConfigStore.SCRIPT_TEMPLATE_EXAMPLE, 1080, 2400
        )
        assertNotNull(template)
        assertEquals("脚本方案", template!!.name)
        assertEquals(ExecutionMode.SEQUENTIAL, template.executionMode)
        assertEquals(1, template.presetLoopCount)
        assertEquals(3, template.targets.size)
        assertEquals(listOf(ActionType.HOLD, ActionType.HOLD, ActionType.SWIPE), template.targets.map { it.actionType })
        assertEquals(540f, template.targets[0].x, 0.5f)
        assertEquals(600L, template.targets[1].pressDurationMs)
        assertEquals(800f, template.targets[2].endX, 0.5f)
        assertEquals(280L, template.targets[2].swipeDurationMs)

        val custom = "# name: Custom\n# mode: conc\n# loop: 2\nclick 100 200 3\nwait 50\nswipe 10 20 30 40 100 10 2\n"
        val p2 = ClickConfigStore.importPresetFromScript(ctx, custom, 1080, 2400)
        assertNotNull(p2)
        assertEquals("Custom", p2!!.name)
        assertEquals(ExecutionMode.CONCURRENT, p2.executionMode)
        assertEquals(2, p2.presetLoopCount)
        assertEquals(2, p2.targets.size)
        assertEquals(ActionType.TAP, p2.targets[0].actionType)
        assertEquals(3, p2.targets[0].repeatCount)
        assertEquals(50L, p2.targets[0].intervalMs)
        assertEquals(ActionType.SWIPE, p2.targets[1].actionType)
        assertEquals(10L, p2.targets[1].intervalMs)
        assertEquals(100L, p2.targets[1].swipeDurationMs)
        assertEquals(2, p2.targets[1].repeatCount)

        assertNull(ClickConfigStore.importPresetFromScript(ctx, "bogus 1 2", 1080, 2400))
    }

    @Test
    fun deletePreset_cascadesFrozenChildPresetsAndKeepsOthers() {
        val ctx = newContext()
        val sub = ClickPreset(
            id = "local_sub",
            name = "Main.1",
            executionMode = ExecutionMode.CONCURRENT,
            isFrozen = true,
            targets = mutableListOf(ClickTarget(id = 1, index = 1, x = 10f, y = 20f))
        )
        val main = ClickPreset(
            id = "local_main",
            name = "Main",
            executionMode = ExecutionMode.SEQUENTIAL,
            targets = mutableListOf(
                ClickTarget(
                    id = 1, index = 1, x = 5f, y = 6f,
                    actionType = ActionType.SUB_PRESET, refPresetId = "local_sub"
                )
            )
        )
        val createdMain = ClickConfigStore.createPresetBatchAndActivate(ctx, listOf(sub), main)
        val other = ClickConfigStore.createPreset(ctx, name = "Other")
        val childId = ClickConfigStore.loadPresets(ctx).first { it.parentPresetId == createdMain.id }.id

        assertTrue(ClickConfigStore.deletePreset(ctx, createdMain.id))
        val remaining = ClickConfigStore.loadPresets(ctx)
        assertTrue(remaining.none { it.id == createdMain.id })
        assertTrue(remaining.none { it.id == childId })
        assertTrue(remaining.any { it.id == other.id })
    }

    @Test
    fun renamePreset_updatesFrozenChildNames() {
        val ctx = newContext()
        val sub = ClickPreset(
            id = "local_sub",
            name = "Main.1",
            executionMode = ExecutionMode.CONCURRENT,
            isFrozen = true,
            targets = mutableListOf(ClickTarget(id = 1, index = 1, x = 10f, y = 20f))
        )
        val main = ClickPreset(
            id = "local_main",
            name = "Main",
            executionMode = ExecutionMode.SEQUENTIAL,
            targets = mutableListOf(
                ClickTarget(
                    id = 1, index = 1, x = 5f, y = 6f,
                    actionType = ActionType.SUB_PRESET, refPresetId = "local_sub"
                )
            )
        )
        val createdMain = ClickConfigStore.createPresetBatchAndActivate(ctx, listOf(sub), main)
        assertTrue(ClickConfigStore.renamePreset(ctx, createdMain.id, "Renamed"))
        val child = ClickConfigStore.loadPresets(ctx).first { it.parentPresetId == createdMain.id }
        assertEquals("Renamed.1", child.name)
    }

    @Test
    fun quickTriggerConfig_defaultsToSafeAreaAndPersistsOverrides() {
        val ctx = newContext()
        val defaults = ClickConfigStore.loadQuickTriggerConfig(ctx, "preset_x")
        assertEquals(0.84f, defaults.normX, 1e-4f)
        assertEquals(0.78f, defaults.normY, 1e-4f)
        val modelDefault = PresetQuickTriggerConfig(presetId = "p")
        assertEquals(0.84f, modelDefault.normX, 1e-4f)
        assertEquals(0.78f, modelDefault.normY, 1e-4f)

        ClickConfigStore.saveQuickTriggerConfig(
            ctx, defaults.copy(normX = 0.3f, normY = 0.6f, sizeDp = 48, shapeMode = PresetQuickTriggerConfig.SHAPE_CIRCLE)
        )
        val loaded = ClickConfigStore.loadQuickTriggerConfig(ctx, "preset_x")
        assertEquals(0.3f, loaded.normX, 1e-4f)
        assertEquals(0.6f, loaded.normY, 1e-4f)
        assertEquals(48, loaded.sizeDp)
        assertEquals(PresetQuickTriggerConfig.SHAPE_CIRCLE, loaded.shapeMode)
    }

    @Test
    fun clickTarget_remapToScreenPreservesNormalizedPosition() {
        val t = ClickTarget(id = 1, index = 1, x = 356f, y = 1901f)
        t.setStartPixel(356f, 1901f, 1080, 2400)
        t.remapToScreen(720, 1280)
        assertEquals(356f / 1079f * 719f, t.x, 0.75f)
        assertEquals(1901f / 2399f * 1279f, t.y, 0.75f)
        t.remapToScreen(1080, 2400)
        assertEquals(356f, t.x, 0.75f)
        assertEquals(1901f, t.y, 0.75f)
    }
}
