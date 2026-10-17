package com.theneotic.vinyltune.data.appicon

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.DrawableRes
import com.theneotic.vinyltune.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class VinyltuneAppIcon(
    val id: String,
    val title: String,
    val subtitle: String,
    val author: String = "Vinyltune Studio",
    val accentHex: String,
    @DrawableRes val iconDrawableResId: Int,
    @DrawableRes val heroDrawableResId: Int,
    val aliasClassName: String,
    val isDefault: Boolean = false
)

class VinyltuneAppIconManager(private val context: Context) {
    private val packageManager: PackageManager = context.packageManager
    private val prefs = context.getSharedPreferences("vinyltune_app_icon_prefs", Context.MODE_PRIVATE)

    private val _activeIconId = MutableStateFlow(getActiveIconIdInternal())
    val activeIconId: StateFlow<String> = _activeIconId.asStateFlow()

    companion object {
        const val PREF_SELECTED_ICON = "selected_icon_id"
        const val DEFAULT_ICON_ID = "default"

        val AVAILABLE_ICONS = listOf(
            VinyltuneAppIcon(
                id = DEFAULT_ICON_ID,
                title = "Vinyltune Classic",
                subtitle = "Original signature vinyl turntable emblem",
                author = "Vinyltune Studio",
                accentHex = "#E50914",
                iconDrawableResId = R.mipmap.ic_launcher,
                heroDrawableResId = R.mipmap.ic_launcher,
                aliasClassName = "com.theneotic.vinyltune.launcher.DefaultIconAlias",
                isDefault = true
            ),
            VinyltuneAppIcon(
                id = "celestial_smoke",
                title = "Celestial Smoke",
                subtitle = "Astral smoky auroras with radiant monogram emblem",
                author = "Vinyltune Design Lab",
                accentHex = "#80DEEA",
                iconDrawableResId = R.drawable.ic_pack_celestial_smoke,
                heroDrawableResId = R.drawable.ic_hero_celestial_smoke,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconCelestialSmoke"
            ),
            VinyltuneAppIcon(
                id = "celestial_eclipse",
                title = "Celestial Eclipse",
                subtitle = "Total solar corona with midnight lunar alignment",
                author = "Vinyltune Design Lab",
                accentHex = "#FFD54F",
                iconDrawableResId = R.drawable.ic_pack_celestial_eclipse,
                heroDrawableResId = R.drawable.ic_hero_celestial_eclipse,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconCelestialEclipse"
            ),
            VinyltuneAppIcon(
                id = "cosmic_crescent",
                title = "Cosmic Crescent",
                subtitle = "Luminous deep space nebula with radiant crescent orbit",
                author = "Vinyltune Design Lab",
                accentHex = "#F48FB1",
                iconDrawableResId = R.drawable.ic_pack_cosmic_crescent,
                heroDrawableResId = R.drawable.ic_hero_cosmic_crescent,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconCosmicCrescent"
            ),
            VinyltuneAppIcon(
                id = "elegant_pastel",
                title = "Elegant Pastel",
                subtitle = "Minimalist high-fashion curves in soft muted tones",
                author = "Vinyltune Design Lab",
                accentHex = "#E0C38C",
                iconDrawableResId = R.drawable.ic_pack_elegant_pastel,
                heroDrawableResId = R.drawable.ic_hero_elegant_pastel,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconElegantPastel"
            ),
            VinyltuneAppIcon(
                id = "sakura_monogram",
                title = "Sakura Monogram",
                subtitle = "Poetic cherry blossom petals with warm gold accents",
                author = "Vinyltune Design Lab",
                accentHex = "#F8BBD0",
                iconDrawableResId = R.drawable.ic_pack_sakura_monogram,
                heroDrawableResId = R.drawable.ic_hero_sakura_monogram,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconSakuraMonogram"
            ),
            VinyltuneAppIcon(
                id = "aqua_element",
                title = "Aqua Element",
                subtitle = "Dynamic liquid ripples and crystalline droplet physics",
                author = "Vinyltune Design Lab",
                accentHex = "#29B6F6",
                iconDrawableResId = R.drawable.ic_pack_aqua_element,
                heroDrawableResId = R.drawable.ic_hero_aqua_element,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconAquaElement"
            ),
            VinyltuneAppIcon(
                id = "glossy_pastel",
                title = "Glossy Pastel",
                subtitle = "Glassmorphic studio shine with iridescent specular highlights",
                author = "Vinyltune Design Lab",
                accentHex = "#CE93D8",
                iconDrawableResId = R.drawable.ic_pack_glossy_pastel,
                heroDrawableResId = R.drawable.ic_hero_glossy_pastel,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconGlossyPastel"
            ),
            VinyltuneAppIcon(
                id = "blush_ribbon",
                title = "Blush Ribbon",
                subtitle = "Sculptural silk ribbon floating gracefully on blush velvet",
                author = "Vinyltune Design Lab",
                accentHex = "#EC407A",
                iconDrawableResId = R.drawable.ic_pack_blush_ribbon,
                heroDrawableResId = R.drawable.ic_hero_blush_ribbon,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconBlushRibbon"
            ),
            VinyltuneAppIcon(
                id = "lavender_blossom",
                title = "Lavender Blossom",
                subtitle = "Botanical lavender sprigs with soothing Provence fragrance",
                author = "Vinyltune Design Lab",
                accentHex = "#AB47BC",
                iconDrawableResId = R.drawable.ic_pack_lavender_blossom,
                heroDrawableResId = R.drawable.ic_hero_lavender_blossom,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconLavenderBlossom"
            ),
            VinyltuneAppIcon(
                id = "neon_pixel",
                title = "Neon Pixel",
                subtitle = "Retro cyberpunk arcade 8-bit glyph with electric glow",
                author = "Vinyltune Design Lab",
                accentHex = "#00E676",
                iconDrawableResId = R.drawable.ic_pack_neon_pixel,
                heroDrawableResId = R.drawable.ic_hero_neon_pixel,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconNeonPixel"
            )
        )
    }

    private fun getActiveIconIdInternal(): String {
        val savedId = prefs.getString(PREF_SELECTED_ICON, null)
        if (savedId != null && AVAILABLE_ICONS.any { it.id == savedId }) {
            return savedId
        }

        // Check which component is enabled in package manager
        for (icon in AVAILABLE_ICONS) {
            val comp = ComponentName(context.packageName, icon.aliasClassName)
            val state = packageManager.getComponentEnabledSetting(comp)
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return icon.id
            }
        }

        return DEFAULT_ICON_ID
    }

    fun getActiveIcon(): VinyltuneAppIcon {
        val id = _activeIconId.value
        return AVAILABLE_ICONS.firstOrNull { it.id == id } ?: AVAILABLE_ICONS.first()
    }

    suspend fun selectIcon(iconId: String): Boolean = withContext(Dispatchers.IO) {
        val targetIcon = AVAILABLE_ICONS.firstOrNull { it.id == iconId } ?: return@withContext false

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val settings = AVAILABLE_ICONS.map { icon ->
                    val componentName = ComponentName(context.packageName, icon.aliasClassName)
                    val newState = if (icon.id == targetIcon.id) {
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    } else {
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    }
                    PackageManager.ComponentEnabledSetting(componentName, newState, PackageManager.DONT_KILL_APP)
                }
                packageManager.setComponentEnabledSettings(settings)
            } else {
                val targetComponent = ComponentName(context.packageName, targetIcon.aliasClassName)
                packageManager.setComponentEnabledSetting(
                    targetComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
                AVAILABLE_ICONS.filterNot { it.id == targetIcon.id }.forEach { icon ->
                    val comp = ComponentName(context.packageName, icon.aliasClassName)
                    packageManager.setComponentEnabledSetting(
                        comp,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }

            prefs.edit().putString(PREF_SELECTED_ICON, targetIcon.id).apply()
            _activeIconId.value = targetIcon.id
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun restoreLauncherEntry() = withContext(Dispatchers.IO) {
        val activeId = getActiveIconIdInternal()
        selectIcon(activeId)
    }
}
