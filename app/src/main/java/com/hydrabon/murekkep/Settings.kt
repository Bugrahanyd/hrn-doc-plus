package com.hydrabon.murekkep

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class PenButtonAction(val label: String) { SILGI("Basılıyken silgi"), KEMENT("Basılıyken kement"), YOK("Hiçbir şey") }

/** Kalıcı ayarlar ve araç durumu (Compose bunları izler). */
class Settings(ctx: Context) {
    private val sp: SharedPreferences = ctx.getSharedPreferences("ayarlar", Context.MODE_PRIVATE)

    var fingerDraws by pref("parmakCizer", false)
    var shapeHold by pref("sekilBekle", true)
    var twoFingerUndo by pref("ikiParmakGeriAl", true)
    var penButton by mutableStateOf(runCatching { PenButtonAction.valueOf(sp.getString("kalemDugme", "SILGI")!!) }.getOrDefault(PenButtonAction.SILGI))
        private set
    fun choosePenButton(a: PenButtonAction) { penButton = a; sp.edit().putString("kalemDugme", a.name).apply() }

    var tool by mutableStateOf(Tool.KALEM)
    var penKind by mutableStateOf(PenKind.of(sp.getInt("kalemTuru", 0)))
        private set
    fun choosePenKind(k: PenKind) { penKind = k; sp.edit().putInt("kalemTuru", k.code).apply() }

    var eraserMode by mutableStateOf(if (sp.getInt("silgiTuru", 0) == 1) EraserMode.KISMI else EraserMode.CIZGI)
        private set
    fun chooseEraserMode(m: EraserMode) { eraserMode = m; sp.edit().putInt("silgiTuru", m.ordinal).apply() }
    var eraseOnlyHighlighter by mutableStateOf(false)

    // Kalem ve fosforlu için 6'şar sık renk, 3'er kalınlık
    val penColors = intList("kalemRenk", listOf(0xFF1B1B1F, 0xFF1F4FD1, 0xFFD32F2F, 0xFF2E7D32, 0xFF7B1FA2, 0xFFEF6C00).map { it.toInt() })
    val hlColors = intList("fosRenk", listOf(0xFFFFEB3B, 0xFF7CFC5A, 0xFF4FC3F7, 0xFFFF80AB, 0xFFFFAB40, 0xFFB388FF).map { it.toInt() })
    val penSizes = floatList("kalemBoy", listOf(2.2f, 3.6f, 6f))
    val hlSizes = floatList("fosBoy", listOf(16f, 24f, 34f))
    val eraserSizes = floatList("silgiBoy", listOf(10f, 22f, 45f))

    var penColorIdx by intPref("kalemRenkSec", 0)
    var hlColorIdx by intPref("fosRenkSec", 0)
    var penSizeIdx by intPref("kalemBoySec", 1)
    var hlSizeIdx by intPref("fosBoySec", 1)
    var eraserSizeIdx by intPref("silgiBoySec", 1)

    val currentColor: Int get() = if (tool == Tool.FOSFORLU) hlColors[hlColorIdx] else penColors[penColorIdx]
    val currentSize: Float get() = if (tool == Tool.FOSFORLU) hlSizes[hlSizeIdx] else penSizes[penSizeIdx]
    val eraserRadius: Float get() = eraserSizes[eraserSizeIdx]

    fun setColorAt(i: Int, c: Int) {
        val list = if (tool == Tool.FOSFORLU) hlColors else penColors
        list[i] = c
        saveIntList(if (tool == Tool.FOSFORLU) "fosRenk" else "kalemRenk", list)
    }

    fun setSizeAt(i: Int, s: Float) {
        val (list, key) = when (tool) {
            Tool.FOSFORLU -> hlSizes to "fosBoy"
            Tool.SILGI -> eraserSizes to "silgiBoy"
            else -> penSizes to "kalemBoy"
        }
        list[i] = s
        sp.edit().putString(key, list.joinToString(",")).apply()
    }

    // --- yardımcılar ---
    private fun pref(key: String, def: Boolean) = object : kotlin.properties.ReadWriteProperty<Any?, Boolean> {
        val state = mutableStateOf(sp.getBoolean(key, def))
        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = state.value
        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: Boolean) { state.value = value; sp.edit().putBoolean(key, value).apply() }
    }

    private fun intPref(key: String, def: Int) = object : kotlin.properties.ReadWriteProperty<Any?, Int> {
        val state = mutableStateOf(sp.getInt(key, def))
        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = state.value
        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: Int) { state.value = value; sp.edit().putInt(key, value).apply() }
    }

    private fun intList(key: String, def: List<Int>): androidx.compose.runtime.snapshots.SnapshotStateList<Int> {
        val saved = sp.getString(key, null)?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == def.size }
        return androidx.compose.runtime.mutableStateListOf<Int>().apply { addAll(saved ?: def) }
    }

    private fun saveIntList(key: String, list: List<Int>) = sp.edit().putString(key, list.joinToString(",")).apply()

    private fun floatList(key: String, def: List<Float>): androidx.compose.runtime.snapshots.SnapshotStateList<Float> {
        val saved = sp.getString(key, null)?.split(",")?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == def.size }
        return androidx.compose.runtime.mutableStateListOf<Float>().apply { addAll(saved ?: def) }
    }

    var askedStorage by pref("depoSoruldu", false)
}
