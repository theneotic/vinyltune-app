package com.theneotic.vinyltune.vinyl.model

import android.net.Uri

enum class ExperiencePreset(val displayName: String, val description: String) {
    MODERN("Modern", "Liquid Glass UI, Bento Library, clean cover & Spotify-style AOD."),
    HYBRID_DECK("Hybrid Deck", "Modern browsing with an interactive vinyl turntable player."),
    FULL_VINYL("Full Vinyl", "Crate digging, spinning vinyl mini-player, deck & glowing vinyl AOD."),
    CUSTOM("Custom Mix", "Per-surface overrides with independent audio warmth.")
}

enum class SurfaceStyle { MODERN, VINYL }

enum class VinylGraphicsTier(val displayName: String) {
    CLASSIC_2D("Classic 2D"),
    PRO_AGSL_1000X("1000x Pro AGSL")
}

enum class PlinthStyle(val displayName: String) {
    WALNUT_WOOD("Walnut Wood"),
    BAMBOO_WOOD("Bamboo Wood"),
    MATTE_BLACK("Matte Black"),
    BRUSHED_ALUMINUM_DJ("Brushed DJ Metal"),
    MINIMAL_WHITE("Minimal White"),
    NEON_ARTIST_LED("Neon Artist LED")
}

enum class PlatterStyle(val displayName: String) {
    OPAQUE_BLACK("Opaque Black"),
    FROSTED_ACRYLIC("Frosted Acrylic"),
    CLEAR_GLASS_WITH_BELT("Clear Glass Belt")
}

enum class VinylPressing(val displayName: String) {
    AUTO_SOLID("Auto Solid"),
    AUTO_SPLATTER("Splatter Wax"),
    AUTO_SPLIT("Split Color"),
    TRANSLUCENT_COLORED("Smoked Color"),
    LIQUID_FILLED("Liquid Filled"),
    PICTURE_DISC("Picture Disc"),
    CLASSIC_BLACK("Classic Black")
}

enum class TonearmStyle(val displayName: String) {
    STRAIGHT_MATTE_BLACK("Straight Carbon"),
    METALLIC_S_CURVE("S-Curve Chrome"),
    GOLD_VINTAGE("Gold Vintage")
}

enum class CounterweightStyle(val displayName: String) {
    CHROME_CYLINDER("Chrome"),
    BRASS_RING("Brass Ring"),
    NEON_GLOW("Neon Glow"),
    CRYSTAL("Crystal"),
    SPINNING_GEAR("Gear")
}

enum class StylusEffect(val displayName: String, val iconGlyph: String) {
    NONE("Off", "○"),
    FIRE_BURNOUT("Fire", "🔥"),
    SMOKE("Smoke", "💨"),
    LIGHTNING("Lightning", "⚡"),
    WATER_RIPPLES("Water", "💧"),
    GLITTER("Glitter", "✨"),
    FLOWERS("Flowers", "🌸"),
    GLOWING_SCAR("Scar", "✦")
}

data class ExperienceConfig(
    val preset: ExperiencePreset = ExperiencePreset.HYBRID_DECK,
    val playerStyle: SurfaceStyle = SurfaceStyle.VINYL,
    val miniPlayerStyle: SurfaceStyle = SurfaceStyle.MODERN,
    val homeAndLibraryStyle: SurfaceStyle = SurfaceStyle.MODERN,
    val searchStyle: SurfaceStyle = SurfaceStyle.MODERN,
    val aodStyle: SurfaceStyle = SurfaceStyle.VINYL,
    val enableLandscapeDualDeck: Boolean = true,
    val enableVinylAnalogDsp: Boolean = false,
    val graphicsTier: VinylGraphicsTier = VinylGraphicsTier.PRO_AGSL_1000X,
) {
    companion object {
        fun fromPreset(preset: ExperiencePreset): ExperienceConfig = when (preset) {
            ExperiencePreset.MODERN -> ExperienceConfig(
                preset = preset,
                playerStyle = SurfaceStyle.MODERN,
                miniPlayerStyle = SurfaceStyle.MODERN,
                homeAndLibraryStyle = SurfaceStyle.MODERN,
                searchStyle = SurfaceStyle.MODERN,
                aodStyle = SurfaceStyle.MODERN,
                enableVinylAnalogDsp = false,
            )
            ExperiencePreset.HYBRID_DECK -> ExperienceConfig(
                preset = preset,
                playerStyle = SurfaceStyle.VINYL,
                miniPlayerStyle = SurfaceStyle.MODERN,
                homeAndLibraryStyle = SurfaceStyle.MODERN,
                searchStyle = SurfaceStyle.MODERN,
                aodStyle = SurfaceStyle.VINYL,
                enableVinylAnalogDsp = false,
            )
            ExperiencePreset.FULL_VINYL -> ExperienceConfig(
                preset = preset,
                playerStyle = SurfaceStyle.VINYL,
                miniPlayerStyle = SurfaceStyle.VINYL,
                homeAndLibraryStyle = SurfaceStyle.VINYL,
                searchStyle = SurfaceStyle.VINYL,
                aodStyle = SurfaceStyle.VINYL,
                enableVinylAnalogDsp = true,
            )
            ExperiencePreset.CUSTOM -> ExperienceConfig(preset = preset)
        }
    }
}

data class VinylDeckConfig(
    val plinthStyle: PlinthStyle = PlinthStyle.WALNUT_WOOD,
    val platterStyle: PlatterStyle = PlatterStyle.FROSTED_ACRYLIC,
    val vinylPressing: VinylPressing = VinylPressing.AUTO_SPLATTER,
    val tonearmStyle: TonearmStyle = TonearmStyle.METALLIC_S_CURVE,
    val counterweightStyle: CounterweightStyle = CounterweightStyle.BRASS_RING,
    val stylusEffect: StylusEffect = StylusEffect.FIRE_BURNOUT,
    val showPitchSlider: Boolean = true,
    val enablePatina: Boolean = true,
    val enableDeadWaxSignature: Boolean = true,
    val enableGrooveLyrics: Boolean = true,
) {
    fun toShareUri(): String = Uri.Builder()
        .scheme("vinyltune")
        .authority("deck")
        .appendQueryParameter("plinth", plinthStyle.name)
        .appendQueryParameter("platter", platterStyle.name)
        .appendQueryParameter("pressing", vinylPressing.name)
        .appendQueryParameter("arm", tonearmStyle.name)
        .appendQueryParameter("weight", counterweightStyle.name)
        .appendQueryParameter("fx", stylusEffect.name)
        .appendQueryParameter("pitch", showPitchSlider.toString())
        .appendQueryParameter("patina", enablePatina.toString())
        .appendQueryParameter("sig", enableDeadWaxSignature.toString())
        .appendQueryParameter("groove", enableGrooveLyrics.toString())
        .build()
        .toString()

    companion object {
        fun fromShareUri(uriString: String): VinylDeckConfig? = runCatching {
            val uri = Uri.parse(uriString.trim())
            if (uri.scheme != "vinyltune" || uri.host != "deck") return null
            VinylDeckConfig(
                plinthStyle = enumOr(uri.getQueryParameter("plinth"), PlinthStyle.WALNUT_WOOD),
                platterStyle = enumOr(uri.getQueryParameter("platter"), PlatterStyle.FROSTED_ACRYLIC),
                vinylPressing = enumOr(uri.getQueryParameter("pressing"), VinylPressing.AUTO_SPLATTER),
                tonearmStyle = enumOr(uri.getQueryParameter("arm"), TonearmStyle.METALLIC_S_CURVE),
                counterweightStyle = enumOr(uri.getQueryParameter("weight"), CounterweightStyle.BRASS_RING),
                stylusEffect = enumOr(uri.getQueryParameter("fx"), StylusEffect.FIRE_BURNOUT),
                showPitchSlider = uri.getQueryParameter("pitch")?.toBooleanStrictOrNull() ?: true,
                enablePatina = uri.getQueryParameter("patina")?.toBooleanStrictOrNull() ?: true,
                enableDeadWaxSignature = uri.getQueryParameter("sig")?.toBooleanStrictOrNull() ?: true,
                enableGrooveLyrics = uri.getQueryParameter("groove")?.toBooleanStrictOrNull() ?: true,
            )
        }.getOrNull()

        private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
            name?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: fallback
    }
}
