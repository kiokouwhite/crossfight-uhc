#version 330
#extension GL_ARB_separate_shader_objects : require

// Effet d'ecran fait d'une planche d'images toute faite (une grille d'images animees, achetee ou libre) :
// le shader ne dessine rien lui-meme, il pose les images sur les bords, les fait defiler, et etire le monde.
// Changer d'effet = changer de planche (textures/effect/<nom>.png) et de grille dans le JSON.
// PAS ENCORE ESSAYE EN JEU. Si les images apparaissent la tete en bas, inverser la ligne marquee "SENS".

#include <minecraft:globals.glsl>

uniform sampler2D InSampler;
uniform sampler2D FlipSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform PlancheConfig {
    vec4 ColorA;      // la teinte du voile, et celle des images si Tint vaut 1
    vec4 Grid;        // colonnes, lignes, nombre d'images, images par seconde
    float Intensity;  // 0 a 1
    float Distort;    // 1 : le monde est etire sur les bords
    float Tint;       // 0 : les couleurs de la planche ; 1 : la planche recoloree a la teinte ColorA
    float Size;       // hauteur d'une image, en fraction de la hauteur de l'ecran
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }

// L'image numero f de la planche, au point l de cette image (0..1, y vers le haut).
vec4 image(float f, vec2 l) {
    f = mod(f, Grid.z);
    vec2 cell = vec2(mod(f, Grid.x), floor(f / Grid.x));
    vec2 uv = (cell + vec2(l.x, 1.0 - l.y)) / Grid.xy;   // SENS
    return texture(FlipSampler, uv);
}

void main() {
    float t = GameTime * 1200.0;
    vec2 uv = texCoord, dir = uv - 0.5;
    float aspect = OutSize.x / OutSize.y;
    vec2 c = dir;
    c.x *= aspect;
    float bords = smoothstep(0.30, 0.90, length(c));

    // Le monde, etire vers l'exterieur et irise sur les bords.
    float k = Distort * Intensity * bords * 0.11;
    vec3 col = vec3(0.0);
    for (int i = 0; i < 6; i++) {
        vec2 o = dir * k * float(i) / 5.0;
        col.r += texture(InSampler, uv - o * 1.30).r;
        col.g += texture(InSampler, uv - o).g;
        col.b += texture(InSampler, uv - o * 0.70).b;
    }
    col /= 6.0;
    float voile = pow(bords, 1.6);
    col = mix(col, col * (1.0 - 0.30 * voile) + ColorA.rgb * 0.22 * voile, Intensity);

    // Six images de la planche : trois par cote, celles de droite en miroir, chacune decalee dans le temps.
    vec4 pose = vec4(0.0);
    for (int i = 0; i < 6; i++) {
        float fi = float(i), cote = mod(fi, 2.0), rang = floor(fi / 2.0);
        vec2 centre = vec2(mix(0.10, 0.90, cote), 0.20 + rang * 0.30);
        vec2 l = (uv - centre) * vec2(aspect, 1.0) / Size + 0.5;
        if (cote > 0.5) l.x = 1.0 - l.x;
        float dedans = step(0.0, l.x) * step(l.x, 1.0) * step(0.0, l.y) * step(l.y, 1.0);
        float f = floor(t * Grid.w + hash(vec2(fi, 3.0)) * Grid.z);
        vec4 s = image(f, clamp(l, 0.0, 1.0)) * dedans;
        pose.rgb = mix(pose.rgb, s.rgb, s.a);
        pose.a = max(pose.a, s.a);
    }
    float lum = dot(pose.rgb, vec3(0.299, 0.587, 0.114));
    vec3 teinte = mix(pose.rgb, ColorA.rgb * (0.35 + lum), Tint);
    col = mix(col, teinte, pose.a * Intensity);
    col += teinte * pose.a * Intensity * 0.25;
    fragColor = vec4(col, 1.0);
}
