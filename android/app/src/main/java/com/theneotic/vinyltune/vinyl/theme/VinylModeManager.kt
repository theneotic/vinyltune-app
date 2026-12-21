package com.theneotic.vinyltune.vinyl.theme

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.PowerManager
import com.theneotic.vinyltune.vinyl.model.CounterweightStyle
import com.theneotic.vinyltune.vinyl.model.ExperienceConfig
import com.theneotic.vinyltune.vinyl.model.ExperiencePreset
import com.theneotic.vinyltune.vinyl.model.PlatterStyle
import com.theneotic.vinyltune.vinyl.model.PlinthStyle
import com.theneotic.vinyltune.vinyl.model.StylusEffect
import com.theneotic.vinyltune.vinyl.model.SurfaceStyle
import com.theneotic.vinyltune.vinyl.model.TonearmStyle
import com.theneotic.vinyltune.vinyl.model.VinylDeckConfig
import com.theneotic.vinyltune.vinyl.model.VinylGraphicsTier
import com.theneotic.vinyltune.vinyl.model.VinylPressing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single source of truth for Vinyltune's Dual-Experience state (`ExperienceConfig`)
 * and custom turntable hardware/FX state (`VinylDeckConfig`).
 * Persisted cleanly in SharedPreferences and exposed as live StateFlows so switching
 * Modern <-> Vinyl swaps Compose slots with zero audio interruption.
 */
object VinylModeManager {
    private const val PREFS_NAME = "vinyltune_experience_prefs"

    private var prefs: SharedPreferences? = null

    private val _experience = MutableStateFlow(ExperienceConfig())
    val experience: StateFlow<ExperienceConfig> = _experience.asStateFlow()

    private val _deck = MutableStateFlow(VinylDeckConfig())
    val deck: StateFlow<VinylDeckConfig> = _deck.asStateFlow()

    fun init(context: Context) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val defaultTier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && powerManager?.isPowerSaveMode != true) {
            VinylGraphicsTier.PRO_AGSL_1000X
        } else {
            VinylGraphicsTier.CLASSIC_2D
        }

        _experience.value = ExperienceConfig(
            preset = enumOr(sp.getString("preset", null), ExperiencePreset.HYBRID_DECK),
            playerStyle = enumOr(sp.getString("playerStyle", null), SurfaceStyle.VINYL),
            miniPlayerStyle = enumOr(sp.getString("miniPlayerStyle", null), SurfaceStyle.MODERN),
            homeAndLibraryStyle = enumOr(sp.getString("homeAndLibraryStyle", null), SurfaceStyle.MODERN),
            searchStyle = enumOr(sp.getString("searchStyle", null), SurfaceStyle.MODERN),
            aodStyle = enumOr(sp.getString("aodStyle", null), SurfaceStyle.VINYL),
            enableLandscapeDualDeck = sp.getBoolean("enableLandscapeDualDeck", true),
            enableVinylAnalogDsp = sp.getBoolean("enableVinylAnalogDsp", false),
            graphicsTier = enumOr(sp.getString("graphicsTier", null), defaultTier),
        )

        _deck.value = VinylDeckConfig(
            plinthStyle = enumOr(sp.getString("plinthStyle", null), PlinthStyle.WALNUT_WOOD),
            platterStyle = enumOr(sp.getString("platterStyle", null), PlatterStyle.FROSTED_ACRYLIC),
            vinylPressing = enumOr(sp.getString("vinylPressing", null), VinylPressing.AUTO_SPLATTER),
            tonearmStyle = enumOr(sp.getString("tonearmStyle", null), TonearmStyle.METALLIC_S_CURVE),
            counterweightStyle = enumOr(sp.getString("counterweightStyle", null), CounterweightStyle.BRASS_RING),
            stylusEffect = enumOr(sp.getString("stylusEffect", null), StylusEffect.FIRE_BURNOUT),
            showPitchSlider = sp.getBoolean("showPitchSlider", true),
            enablePatina = sp.getBoolean("enablePatina", true),
            enableDeadWaxSignature = sp.getBoolean("enableDeadWaxSignature", true),
            enableGrooveLyrics = sp.getBoolean("enableGrooveLyrics", true),
        )
    }

    fun applyPreset(preset: ExperiencePreset) {
        val current = _experience.value
        val next = ExperienceConfig.fromPreset(preset).copy(
            graphicsTier = current.graphicsTier,
            enableLandscapeDualDeck = current.enableLandscapeDualDeck,
        )
        updateExperience(next)
    }

    fun togglePlayerStyle() {
        val cur = _experience.value
        val nextStyle = if (cur.playerStyle == SurfaceStyle.VINYL) SurfaceStyle.MODERN else SurfaceStyle.VINYL
        updateExperience(cur.copy(preset = ExperiencePreset.CUSTOM, playerStyle = nextStyle))
    }

    fun updateExperience(config: ExperienceConfig) {
        _experience.value = config
        prefs?.edit()?.apply {
            putString("preset", config.preset.name)
            putString("playerStyle", config.playerStyle.name)
            putString("miniPlayerStyle", config.miniPlayerStyle.name)
            putString("homeAndLibraryStyle", config.homeAndLibraryStyle.name)
            putString("searchStyle", config.searchStyle.name)
            putString("aodStyle", config.aodStyle.name)
            putBoolean("enableLandscapeDualDeck", config.enableLandscapeDualDeck)
            putBoolean("enableVinylAnalogDsp", config.enableVinylAnalogDsp)
            putString("graphicsTier", config.graphicsTier.name)
            apply()
        }
    }

    fun updateDeck(config: VinylDeckConfig) {
        _deck.value = config
        prefs?.edit()?.apply {
            putString("plinthStyle", config.plinthStyle.name)
            putString("platterStyle", config.platterStyle.name)
            putString("vinylPressing", config.vinylPressing.name)
            putString("tonearmStyle", config.tonearmStyle.name)
            putString("counterweightStyle", config.counterweightStyle.name)
            putString("stylusEffect", config.stylusEffect.name)
            putBoolean("showPitchSlider", config.showPitchSlider)
            putBoolean("enablePatina", config.enablePatina)
            putBoolean("enableDeadWaxSignature", config.enableDeadWaxSignature)
            putBoolean("enableGrooveLyrics", config.enableGrooveLyrics)
            apply()
        }
    }

    fun importDeckUri(uriString: String): Boolean {
        val parsed = VinylDeckConfig.fromShareUri(uriString) ?: return false
        updateDeck(parsed)
        return true
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        name?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: fallback
}
