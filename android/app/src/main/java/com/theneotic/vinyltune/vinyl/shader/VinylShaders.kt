package com.theneotic.vinyltune.vinyl.shader

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * High-craft AGSL RuntimeShaders for the 1000x Pro Vinyl Turntable (API 33+).
 * All callers MUST check `isAgslAvailable()` and fall back cleanly to 2D Canvas
 * when running on Android 12- or in `CLASSIC_2D` graphics tier.
 */
object VinylShaders {
    fun isAgslAvailable(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /**
     * Anisotropic rotating bowtie sheen + micro-groove waveform reflection
     * tilted dynamically by device gyroscope (`uTiltX`, `uTiltY`).
     */
    const val VINYL_GROOVE_AGSL = """
        uniform float2 uSize;
        uniform float uAngle;
        uniform float2 uTilt;
        uniform float4 uDomColor;
        uniform float4 uSecColor;
        uniform float uEnergy;
        uniform float uPatina;

        half4 main(float2 fragCoord) {
            float2 uv = (fragCoord - uSize * 0.5) / (min(uSize.x, uSize.y) * 0.5);
            float r = length(uv);
            if (r > 1.0 || r < 0.30) {
                return half4(0.0);
            }

            float theta = atan(uv.y, uv.x);
            float lightAngle = -0.65 + uTilt.x * 1.4 + uTilt.y * 0.9;
            float diff = sin((theta - lightAngle) * 2.0);
            float bowtie = pow(max(0.0, diff), 6.0);
            float softBowtie = pow(max(0.0, diff), 2.0);

            // Micro-groove ring modulation synced subtly to spinning angle & audio energy
            float grooveFreq = 195.0;
            float groove = 0.5 + 0.5 * sin(r * grooveFreq + sin(theta * 3.0 + uAngle) * 0.15);
            float microSpec = pow(groove, 4.0) * (0.35 + uEnergy * 0.45);

            // Subtle aged hairline patina on high-playCount records
            float patinaRing = smoothstep(0.92, 1.0, sin(r * 73.0 + theta * 2.0)) * uPatina * 0.18;

            half3 sheenColor = mix(uDomColor.rgb, uSecColor.rgb, clamp(r, 0.0, 1.0));
            half3 highlight = mix(sheenColor, half3(1.0, 0.97, 0.92), 0.72) * (bowtie * (0.42 + uEnergy * 0.25) + microSpec * 0.16);
            half3 rim = uSecColor.rgb * softBowtie * 0.16 + half3(0.85, 0.78, 0.68) * patinaRing;

            float alpha = clamp((bowtie * 0.46 + microSpec * 0.18 + softBowtie * 0.14 + patinaRing) * smoothstep(1.0, 0.96, r) * smoothstep(0.30, 0.34, r), 0.0, 0.78);
            return half4(highlight + rim, alpha);
        }
    """

    /**
     * Liquid-filled translucent vinyl slosh shader driven by accelerometer gravity vector.
     */
    const val LIQUID_SLOSH_AGSL = """
        uniform float2 uSize;
        uniform float uTime;
        uniform float2 uGravity;
        uniform float4 uLiquidA;
        uniform float4 uLiquidB;
        uniform float uEnergy;

        half4 main(float2 fragCoord) {
            float2 uv = (fragCoord - uSize * 0.5) / (min(uSize.x, uSize.y) * 0.5);
            float r = length(uv);
            if (r > 0.97 || r < 0.33) {
                return half4(0.0);
            }
            float2 g = normalize(uGravity + float2(0.001, 0.001));
            float slosh = dot(uv, g);
            float wave = sin(uv.x * 9.0 + uTime * 3.1) * 0.07 + cos(uv.y * 8.0 - uTime * 2.4) * 0.05;
            float fill = smoothstep(-0.22, 0.12 + uEnergy * 0.12, slosh + wave);
            float foam = smoothstep(0.04, 0.0, abs(slosh + wave - 0.05)) * 0.55;
            half3 col = mix(uLiquidA.rgb, uLiquidB.rgb, clamp(0.5 + 0.5 * sin(r * 10.0 - uTime * 1.8), 0.0, 1.0));
            half3 outCol = col + half3(1.0) * foam;
            float alpha = fill * 0.52 * smoothstep(0.97, 0.91, r) * smoothstep(0.33, 0.37, r);
            return half4(outCol, alpha);
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createGrooveShader(): RuntimeShader = RuntimeShader(VINYL_GROOVE_AGSL)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createLiquidShader(): RuntimeShader = RuntimeShader(LIQUID_SLOSH_AGSL)
}
