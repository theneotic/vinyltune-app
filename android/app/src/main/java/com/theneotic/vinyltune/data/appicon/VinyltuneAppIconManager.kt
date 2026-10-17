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
                id = "sakura_blossom",
                title = "Sakura Blossom",
                subtitle = "Delicate pink cherry blossom petals on soft pastel canvas",
                author = "Vinyltune Design Lab",
                accentHex = "#F48FB1",
                iconDrawableResId = R.drawable.ic_launcher_sakura_blossom,
                heroDrawableResId = R.drawable.ic_hero_sakura_blossom,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconSakuraBlossom"
            ),
            VinyltuneAppIcon(
                id = "celestial_gold",
                title = "Celestial Gold",
                subtitle = "Warm champagne minimalism with geometric astral compass",
                author = "Vinyltune Design Lab",
                accentHex = "#E0C38C",
                iconDrawableResId = R.drawable.ic_launcher_celestial_gold,
                heroDrawableResId = R.drawable.ic_hero_celestial_gold,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconCelestialGold"
            ),
            VinyltuneAppIcon(
                id = "oceanic_azure",
                title = "Oceanic Azure",
                subtitle = "Crystalline ocean wave splash with dynamic aquatic flows",
                author = "Vinyltune Design Lab",
                accentHex = "#4FC3F7",
                iconDrawableResId = R.drawable.ic_launcher_oceanic_azure,
                heroDrawableResId = R.drawable.ic_hero_oceanic_azure,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconOceanicAzure"
            ),
            VinyltuneAppIcon(
                id = "royal_lavender",
                title = "Royal Lavender",
                subtitle = "Botanical purple blooms and elegant lavender ribbon",
                author = "Vinyltune Design Lab",
                accentHex = "#B39DDB",
                iconDrawableResId = R.drawable.ic_launcher_royal_lavender,
                heroDrawableResId = R.drawable.ic_hero_royal_lavender,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconRoyalLavender"
            ),
            VinyltuneAppIcon(
                id = "silk_ribbon",
                title = "Silk Ribbon",
                subtitle = "Fluid rose satin curves in graceful sculptural harmony",
                author = "Vinyltune Design Lab",
                accentHex = "#F06292",
                iconDrawableResId = R.drawable.ic_launcher_silk_ribbon,
                heroDrawableResId = R.drawable.ic_hero_silk_ribbon,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconSilkRibbon"
            ),
            VinyltuneAppIcon(
                id = "astral_violet",
                title = "Astral Violet",
                subtitle = "Ethereal periwinkle with cosmic planetary ring and star",
                author = "Vinyltune Design Lab",
                accentHex = "#9FA8DA",
                iconDrawableResId = R.drawable.ic_launcher_astral_violet,
                heroDrawableResId = R.drawable.ic_hero_astral_violet,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconAstralViolet"
            ),
            VinyltuneAppIcon(
                id = "sunset_planet",
                title = "Sunset Planet",
                subtitle = "Dusk-to-dawn gradient with celestial sphere and orbit",
                author = "Vinyltune Design Lab",
                accentHex = "#CE93D8",
                iconDrawableResId = R.drawable.ic_launcher_sunset_planet,
                heroDrawableResId = R.drawable.ic_hero_sunset_planet,
                aliasClassName = "com.theneotic.vinyltune.launcher.IconSunsetPlanet"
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
