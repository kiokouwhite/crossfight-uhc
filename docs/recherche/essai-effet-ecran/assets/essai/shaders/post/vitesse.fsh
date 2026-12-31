#version 330
#extension GL_ARB_separate_shader_objects : require

// Effet d'ecran de vitesse : eclairs sur les bords, traits qui filent, monde etire et irise.
// Meme recette que docs/recherche/apercu-effets-ecran.html, au format des shaders de Minecraft 26.3.
// Premiere version essayee en jeu le 31 decembre 2026 (26.3) ; cette version adoucie reste a essayer.

#include <minecraft:globals.glsl>

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform VitesseConfig {
    vec4 ColorA;      // la teinte du voile et des eclairs
    vec4 ColorB;      // la teinte des traits de vitesse
    float Intensity;  // 0 a 1 (chaque palier est un effet a part : generer.py)
    float Distort;    // 1 : le monde est etire sur les bords ; 0 : il reste intact
    float Burst;      // 1 : l'eclat d'entree sur les bords (a tenir 2 ticks) ; 0 sinon
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}
float fbm(vec2 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 4; i++) { v += a * noise(p); p *= 2.03; a *= 0.5; }
    return v;
}

// Un eclair qui longe le bord : une ligne fine dont la distance au bord ondule lentement, en continu.
// Les troncons allumes changent 3 fois par seconde au plus, en fondu : pas de clignotement (confort, photosensibilite).
float eclair(float bord, float ang, float graine, float t) {
    float tt = t * 3.0 + graine * 0.37;
    float pas = floor(tt), f = fract(tt);
    float n = fbm(vec2(ang * 3.2 + graine * 11.0, t * 0.9 + graine * 5.0));
    float d0 = 0.015 + 0.12 * n;
    float secteur = floor(ang * 2.6 + graine * 4.0);
    float a0 = step(0.55, hash(vec2(mod(pas, 512.0), secteur)));
    float a1 = step(0.55, hash(vec2(mod(pas + 1.0, 512.0), secteur)));
    float allume = mix(a0, a1, smoothstep(0.6, 1.0, f));
    float trait = smoothstep(0.006, 0.0, abs(bord - d0));
    float halo = smoothstep(0.045, 0.0, abs(bord - d0)) * 0.22;
    return (trait + halo) * allume;
}

void main() {
    // GameTime va de 0 a 1 en 24 000 ticks : ramene en secondes (il repart de zero toutes les 20 minutes).
    float t = GameTime * 1200.0;
    vec2 uv = texCoord, dir = uv - 0.5;
    vec2 c = dir;
    c.x *= OutSize.x / OutSize.y;
    float r = length(c), ang = atan(c.y, c.x);
    float bords = smoothstep(0.30, 0.90, r);
    float bord = min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y));

    float k = Distort * Intensity * bords * 0.11;
    vec3 col = vec3(0.0);
    for (int i = 0; i < 6; i++) {
        vec2 o = dir * k * float(i) / 5.0;
        col.r += texture(InSampler, uv - o * 1.30).r;
        col.g += texture(InSampler, uv - o).g;
        col.b += texture(InSampler, uv - o * 0.70).b;
    }
    col /= 6.0;

    float a = ang * 40.0, id = floor(a), fa = fract(a);
    float g = hash(vec2(id, 1.0));
    float p = fract(r * 1.4 - t * (1.6 + g * 2.6) + g * 7.0);
    float traits = smoothstep(0.20, 0.0, abs(fa - 0.5)) * smoothstep(0.0, 0.12, p) * smoothstep(0.65, 0.12, p) * step(0.5, g) * bords;

    float arcs = eclair(bord, ang, 0.0, t) + eclair(bord, ang, 1.0, t) * 0.8;
    float voile = pow(bords, 1.6);

    col = mix(col, col * (1.0 - 0.35 * voile) + ColorA.rgb * 0.32 * voile, Intensity);
    col += Intensity * (ColorB.rgb * traits * 0.45 + mix(ColorA.rgb, vec3(1.0), 0.45) * arcs * 0.85);
    col += ColorB.rgb * Burst * pow(bords, 1.2) * 0.55;
    fragColor = vec4(col, 1.0);
}
