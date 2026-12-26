package sketchware.plus.ui.glass

import androidx.annotation.RequiresApi

@RequiresApi(33)
object GlassShaders {
    /**
     * AGSL Shader for Material Glass refraction.
     * Calculates Signed Distance Fields (SDF) for glass elements, builds normal maps,
     * refracts backdrop pixels, and adds light highlights / edge bevels.
     */
    val REFRACTION_SHADER = """
        uniform shader backdrop;
        uniform float2 resolution;
        uniform float refractionStrength;
        uniform float dispersionStrength;
        uniform float bevelWidth;
        uniform float4 glassColor;

        uniform float4 rects[16];
        uniform float cornerRadii[16];
        uniform int rectCount;

        float sdRoundedBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
        }

        float mapSceneSDF(float2 p) {
            float minDist = 1e5;
            for (int i = 0; i < rectCount; i++) {
                float4 r = rects[i];
                float radius = cornerRadii[i];
                float2 center = r.xy + r.zw * 0.5;
                float2 halfSize = r.zw * 0.5;
                float d = sdRoundedBox(p - center, halfSize, radius);

                float k = 12.0;
                float res = exp2(-k * minDist) + exp2(-k * d);
                minDist = -log2(res) / k;
            }
            return minDist;
        }

        float3 calculateNormal(float2 p) {
            float eps = 1.0;
            float dx = mapSceneSDF(p + float2(eps, 0.0)) - mapSceneSDF(p - float2(eps, 0.0));
            float dy = mapSceneSDF(p + float2(0.0, eps)) - mapSceneSDF(p - float2(0.0, eps));
            return normalize(float3(dx, dy, 2.0));
        }

        half4 main(float2 fragCoord) {
            float d = mapSceneSDF(fragCoord);

            if (d > 0.0) {
                return backdrop.eval(fragCoord);
            }

            float3 N = calculateNormal(fragCoord);
            float2 offset = N.xy * refractionStrength;

            float2 refractedCoord = clamp(fragCoord + offset, float2(0.0), resolution);
            half4 bg = backdrop.eval(refractedCoord);

            float lightDot = max(0.0, dot(N, normalize(float3(-0.5, -0.7, 1.0))));
            float highlight = pow(lightDot, 16.0) * 0.35;

            half4 finalColor = mix(bg, glassColor, glassColor.a);
            finalColor.rgb += float3(highlight);

            return finalColor;
        }
    """.trimIndent()
}
