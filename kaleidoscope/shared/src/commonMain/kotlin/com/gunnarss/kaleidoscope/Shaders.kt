package com.gunnarss.kaleidoscope

/** GLSL ES 3.00, which OpenGL ES 3 and WebGL 2 share. */
internal object Shaders {
    private const val HEADER = """#version 300 es
precision highp float;
precision highp int;
const float PI = 3.14159265;
const float TAU = 6.28318531;
mat2 rotation(float a) { float c = cos(a), s = sin(a); return mat2(c, s, -s, c); }
float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}
"""

    const val FULLSCREEN_VERTEX = """#version 300 es
out vec2 vUv;
void main() {
    vUv = vec2(gl_VertexID == 1 ? 2.0 : 0.0, gl_VertexID == 2 ? 2.0 : 0.0);
    gl_Position = vec4(vUv * 2.0 - 1.0, 0.0, 1.0);
}
"""

    /**
     * Draws a 4x4 grid of shapes. Red is how much of the piece's own color shows, green is a white
     * highlight, blue is shading, and alpha is coverage.
     */
    const val ATLAS = HEADER + """
in vec2 vUv;
out vec4 color;

float segment(vec2 p, vec2 a, vec2 b) {
    vec2 ab = b - a;
    return length(p - a - ab * clamp(dot(p - a, ab) / dot(ab, ab), 0.0, 1.0));
}

// Folds the plane into a twelfth, so that whatever is drawn there gets a snowflake's symmetry.
vec2 sixfold(vec2 p) {
    float a = abs(mod(atan(p.y, p.x) + PI / 6.0, PI / 3.0) - PI / 6.0);
    return length(p) * vec2(cos(a), sin(a));
}

vec4 snowflake(vec2 p, float seed, float px) {
    vec2 q = sixfold(p);
    float width = mix(0.018, 0.034, hash(vec2(seed, 1.7)));
    float d = segment(q, vec2(0.0), vec2(0.9, 0.0)) - width;
    float taper = mix(0.25, 0.75, hash(vec2(seed, 2.3)));
    for (int i = 0; i < 6; i++) {
        float t = 0.2 + 0.125 * float(i);
        if (hash(vec2(seed, 10.0 + float(i))) < 0.22) continue;
        float reach = mix(0.1, 0.42, hash(vec2(seed, 20.0 + float(i)))) * mix(1.0, 1.0 - t, taper);
        reach = min(reach, t * 0.95);
        vec2 from = vec2(t, 0.0);
        vec2 to = from + reach * vec2(0.5, 0.866);
        d = min(d, segment(q, from, to) - width * 0.75);
        if (reach > 0.2) {
            vec2 twig = mix(from, to, 0.6);
            d = min(d, segment(q, twig, twig + vec2(reach * 0.4, 0.0)) - width * 0.55);
        }
    }
    float hexagon = mod(seed, 2.0) < 0.5 ? q.x : dot(q, vec2(0.866, 0.5));
    float plate = mix(0.12, 0.34, hash(vec2(seed, 5.1)));
    d = min(d, abs(hexagon - plate) - width * 0.8);
    d = min(d, abs(hexagon - plate * 0.5) - width * 0.5);
    float line = smoothstep(px, -px, d);
    float pane = smoothstep(px, -px, hexagon - plate) * 0.25;
    float frost = exp(-max(d, 0.0) * 22.0) * 0.16 * smoothstep(1.0, 0.8, length(p));
    float core = smoothstep(0.0, -width, d);
    return vec4(1.0, core * 0.65, 1.0, max(line, max(pane, frost)));
}

vec4 gem(vec2 p, float seed, float px) {
    float sides = 4.0 + mod(seed, 4.0);
    float d = -1.0, second = -1.0, facet = 0.0;
    for (float i = 0.0; i < sides; i++) {
        float a = TAU * (i + 0.45 * hash(vec2(seed, i))) / sides;
        float side = dot(p, vec2(cos(a), sin(a))) - mix(0.52, 0.74, hash(vec2(i, seed + 3.0)));
        if (side > d) { second = d; d = side; facet = i; } else { second = max(second, side); }
    }
    float corner = length(p) - 0.93;
    d = max(d, corner);
    float table = smoothstep(-0.24 - px, -0.24 + px, d);
    float shade = mix(0.86 + 0.12 * p.y, mix(0.7, 1.25, hash(vec2(facet, seed + 9.0))), table);
    float rim = smoothstep(0.035, 0.0, abs(d + 0.02)) * 0.55;
    float ridge = table * smoothstep(0.03, 0.0, d - second) * 0.45;
    float crease = smoothstep(0.018, 0.0, abs(d + 0.24)) * 0.4;
    float glint = smoothstep(0.3, 0.0, length((p - vec2(-0.16, 0.2)) * vec2(1.0, 2.2))) * 0.35;
    return vec4(1.0, max(max(rim, ridge), max(crease, glint)), shade, smoothstep(px, -px, d));
}

vec4 flower(vec2 p, float px) {
    float r = length(p), a = atan(p.y, p.x);
    float petals = abs(cos(a * 3.0));
    float d = r - (0.42 + 0.46 * pow(petals, 0.6));
    float inner = r - (0.2 + 0.26 * pow(abs(sin(a * 3.0)), 0.7));
    float veins = pow(abs(cos(a * 30.0)), 12.0) * smoothstep(0.2, 0.8, r) * 0.18;
    float shade = mix(0.55, 1.1, smoothstep(0.1, 0.8, r));
    shade *= mix(1.0, 0.72, smoothstep(px, -px, inner));
    float eye = smoothstep(px, -px, r - 0.13);
    return vec4(1.0, max(veins, eye * 0.85), shade, smoothstep(px, -px, d));
}

vec4 star(vec2 p, float px) {
    float a = abs(mod(atan(p.y, p.x), PI / 4.0) - PI / 8.0);
    vec2 q = length(p) * vec2(cos(a), sin(a));
    float r = length(p);
    float rays = exp(-abs(p.x) * 34.0) + exp(-abs(p.y) * 34.0);
    vec2 s = rotation(PI / 4.0) * p;
    rays += 0.6 * (exp(-abs(s.x) * 46.0) + exp(-abs(s.y) * 46.0)) * smoothstep(0.6, 0.1, r);
    float light = (rays * pow(max(1.0 - r, 0.0), 1.6) + exp(-r * r * 40.0)) * smoothstep(0.98, 0.7, r);
    return vec4(1.0, clamp(light - 0.45, 0.0, 1.0), 1.0, clamp(light, 0.0, 1.0));
}

vec4 bubble(vec2 p, float px) {
    float r = length(p);
    float cover = smoothstep(px, -px, r - 0.88);
    float rim = smoothstep(0.45, 0.88, r);
    float glint = smoothstep(0.16, 0.08, length((p - vec2(-0.36, 0.4)) * rotation(0.7) * vec2(1.0, 1.9)));
    float back = smoothstep(0.12, 0.0, abs(r - 0.7)) * smoothstep(0.2, 0.9, dot(normalize(p + 1e-4), vec2(0.7, -0.7)));
    return vec4(1.0, max(glint, back * 0.4), 0.8 + 0.4 * rim, cover * max(0.16 + 0.75 * rim * rim, max(glint, back * 0.4)));
}

vec4 leaf(vec2 p, float px) {
    // Where two circles overlap.
    float d = max(length(p - vec2(0.55, 0.0)), length(p + vec2(0.55, 0.0))) - 1.03;
    float spine = smoothstep(0.03, 0.0, abs(p.x)) * 0.5;
    float ribs = smoothstep(0.25, 0.0, abs(fract((p.y - abs(p.x) * 0.9) * 6.0) - 0.5)) * 0.2;
    return vec4(1.0, spine, 1.0 - ribs + 0.25 * p.x, smoothstep(px, -px, d));
}

void main() {
    vec2 grid = vUv * 4.0;
    vec2 cell = floor(grid);
    float tile = cell.x + cell.y * 4.0;
    // Leave a margin, so that mipmaps don't bleed into the neighbors.
    vec2 p = (fract(grid) * 2.0 - 1.0) * 1.1;
    float px = fwidth(grid.x) * 2.2;
    if (tile < 8.0) color = snowflake(p, tile + 3.0, px);
    else if (tile < 12.0) color = gem(p, tile, px);
    else if (tile < 13.0) color = flower(p, px);
    else if (tile < 14.0) color = star(p, px);
    else if (tile < 15.0) color = bubble(p, px);
    else color = leaf(p, px);
    // Pack the shading, which goes above 1, into the available range.
    color.b *= 0.75;
}
"""

    /** Fills the chamber with the photos. Mirroring them once per period keeps the edges seamless. */
    const val PHOTO_GROUND = HEADER + """
in vec2 vUv;
out vec4 color;
uniform sampler2D uPhotos;
uniform float uTime;
uniform float uMid;
uniform float uAmount;
void main() {
    vec2 uv = vUv + 0.012 * (1.0 + uMid) * sin(TAU * vUv.yx * 2.0 + uTime * vec2(0.6, 0.8));
    vec2 mirrored = abs(fract(uv) * 2.0 - 1.0);
    color = vec4(texture(uPhotos, mirrored * 0.998 + 0.001).rgb * uAmount, uAmount);
}
"""

    const val SPRITE_VERTEX = """#version 300 es
precision highp float;
layout(location = 0) in vec4 iPlace;
layout(location = 1) in vec4 iColor;
layout(location = 2) in vec4 iLook;
uniform float uSwell;
out vec2 vUv;
out vec2 vPhotoUv;
flat out vec4 vColor;
flat out float vShine;
void main() {
    vec2 corner = vec2(gl_VertexID & 1, gl_VertexID >> 1) * 2.0 - 1.0;
    float c = cos(iPlace.w), s = sin(iPlace.w);
    // Tumbling around its own axis makes a piece look narrower.
    float turned = cos(iLook.y);
    vec2 squashed = corner * vec2(mix(0.45, 1.0, abs(turned)), 1.0);
    vec2 position = iPlace.xy + mat2(c, s, -s, c) * squashed * iPlace.z * uSwell;
    gl_Position = vec4(position * 2.0 - 1.0, 0.0, 1.0);
    vec2 cell = vec2(mod(iLook.x, 4.0), floor(iLook.x / 4.0));
    vUv = (cell + corner * 0.5 + 0.5) / 4.0;
    // Each piece shows its own part of one photo out of the 2x2 grid.
    vec2 photoCell = floor(fract(iLook.zw * 7.0) * 2.0);
    vPhotoUv = iLook.z < 0.0 ? vec2(-1.0) : (photoCell + 0.25 + 0.5 * iLook.zw + corner * 0.22) * 0.5;
    vColor = iColor;
    vShine = 0.8 + 0.2 * turned;
}
"""

    const val SPRITE_FRAGMENT = HEADER + """
in vec2 vUv;
in vec2 vPhotoUv;
flat in vec4 vColor;
flat in float vShine;
out vec4 color;
uniform sampler2D uAtlas;
uniform sampler2D uPhotos;
uniform float uHasPhotos;
uniform float uSparkle;
void main() {
    vec4 shape = texture(uAtlas, vUv);
    vec3 photo = texture(uPhotos, vPhotoUv).rgb;
    vec3 body = mix(vColor.rgb, photo * mix(vec3(1.0), vColor.rgb, 0.4), vPhotoUv.x < 0.0 ? 0.0 : uHasPhotos);
    body *= shape.b / 0.75 * vShine;
    body = mix(body, vec3(1.0), clamp(shape.g * uSparkle, 0.0, 1.0));
    float alpha = shape.a * vColor.a;
    color = vec4(body * alpha, alpha);
}
"""

    /**
     * `look(p)` returns what a point on the screen sees through the mirrors. `p` has its origin in the middle
     * and reaches 1 at the nearest screen edge.
     */
    private const val FOLD = """
uniform sampler2D uChamber;
uniform vec2 uAspect;
uniform int uFrom;
uniform int uTo;
uniform float uMorph;
uniform float uTurn;
uniform vec2 uTilt;
uniform float uTime;
uniform float uTravel;

vec2 wedge(vec2 p, float count) {
    float sector = TAU / count;
    float a = abs(mod(atan(p.y, p.x) + sector * 0.5, sector) - sector * 0.5);
    return length(p) * vec2(cos(a), sin(a));
}

float zigzag(float x) { return abs(mod(x, 2.0) - 1.0); }

vec2 star(vec2 p) {
    return wedge(p, 8.0) * 0.55;
}

vec2 triangles(vec2 p) {
    p *= 1.15;
    for (int i = 0; i < 12; i++) {
        float before = dot(p, p);
        for (int k = 0; k < 3; k++) {
            float a = TAU * float(k) / 3.0 + PI / 2.0;
            vec2 n = vec2(cos(a), sin(a));
            p -= 2.0 * max(dot(p, n) - 0.38, 0.0) * n;
        }
        if (dot(p, p) == before) break;
    }
    return p * 0.55;
}

// Tiles the Poincare disk with hexagons, four to a corner. Outside the disk is its reflection.
vec2 hyperbolic(vec2 p) {
    p *= 0.98;
    vec2 shift = clamp(uTilt, -1.0, 1.0) * vec2(0.45, 0.3) + 0.08 * vec2(sin(uTime * 0.23), cos(uTime * 0.19));
    // A Moebius transformation moves around inside the disk.
    vec2 top = p - shift;
    vec2 bottom = vec2(1.0 - dot(shift, p), shift.y * p.x - shift.x * p.y);
    p = vec2(dot(top, bottom), top.y * bottom.x - top.x * bottom.y) / max(dot(bottom, bottom), 1e-6);
    float size = dot(p, p);
    if (size > 1.0) p /= size;
    for (int i = 0; i < 16; i++) {
        p = wedge(p, 6.0);
        vec2 fromCenter = p - vec2(1.41421356, 0.0);
        float d = dot(fromCenter, fromCenter);
        if (d >= 1.0) break;
        p = vec2(1.41421356, 0.0) + fromCenter / d;
    }
    return p * 0.85;
}

// The whole numbers must be even. Then going once around the center ends on the same reflection.
vec2 spiral(vec2 p) {
    float depth = log(max(length(p), 1e-4)) - uTravel * 0.9;
    float around = atan(p.y, p.x) / TAU;
    float u = zigzag(around * 6.0 + depth * 0.9);
    float v = zigzag(depth * 1.1 - around * 2.0);
    return vec2(u, v) * 0.42;
}

vec2 fractal(vec2 p) {
    p = wedge(p, 4.0);
    float bend = 0.6 + 0.5 * uTilt.x + 0.12 * sin(uTime * 0.17);
    for (int i = 0; i < 5; i++) {
        p = abs(p) - vec2(0.42, 0.3 + 0.12 * uTilt.y);
        p = rotation(bend) * p * 1.22;
    }
    return p * 0.3;
}

vec2 quasicrystal(vec2 p) {
    p = wedge(p, 5.0);
    vec2 bent = p;
    for (int k = 0; k < 5; k++) {
        float a = TAU * float(k) / 5.0;
        vec2 n = vec2(cos(a), sin(a));
        bent += n * 0.2 * sin(dot(p, n) * 5.0 + uTime * 0.5 + uTravel);
    }
    return bent * 0.5;
}

vec2 fold(int mirrors, vec2 p) {
    vec2 q;
    if (mirrors == 0) q = star(p);
    else if (mirrors == 1) q = triangles(p);
    else if (mirrors == 2) q = hyperbolic(p);
    else if (mirrors == 3) q = spiral(p);
    else if (mirrors == 4) q = fractal(p);
    else q = quasicrystal(p);
    // Turning and tilting moves what is between the mirrors, not the mirrors themselves.
    return rotation(uTurn) * q + uTilt * 0.22 + vec2(uTime * 0.007, 0.5);
}

// Red and blue are looked up slightly apart, like light that is split at the edge of a prism.
// The distance is measured on the screen, so that it looks the same however much the mirrors shrink things.
vec4 lookAt(vec2 q, float split) {
    vec2 dx = dFdx(q), dy = dFdy(q);
    vec2 offset = (dx + dy) * split;
    vec4 middle = textureGrad(uChamber, q, dx, dy);
    if (split > 0.0) {
        middle.r = textureGrad(uChamber, q + offset, dx, dy).r;
        middle.b = textureGrad(uChamber, q - offset, dx, dy).b;
    }
    return middle;
}

vec4 look(vec2 p, float split) {
    vec2 to = fold(uTo, p);
    vec4 color = lookAt(to, split);
    if (uMorph < 1.0) color = mix(lookAt(fold(uFrom, p), split), color, uMorph);
    return color;
}

vec4 glow(vec2 p) {
    vec2 to = fold(uTo, p);
    vec4 color = textureLod(uChamber, to, 4.5) * 0.6 + textureLod(uChamber, to, 6.0) * 0.4;
    if (uMorph < 1.0) {
        vec2 from = fold(uFrom, p);
        vec4 old = textureLod(uChamber, from, 4.5) * 0.6 + textureLod(uChamber, from, 6.0) * 0.4;
        color = mix(old, color, uMorph);
    }
    return color;
}
"""

    const val TRAILS = HEADER + FOLD + """
in vec2 vUv;
out vec4 color;
uniform sampler2D uPrevious;
uniform float uTrails;
uniform float uHueDrift;
uniform vec4 uSound; // bass, mid, treble, blow
uniform float uTurnRate;
uniform float uWave[64];

vec3 shiftHue(vec3 c, float a) {
    const vec3 gray = vec3(0.57735);
    float s = sin(a), k = cos(a);
    return c * k + cross(gray, c) * s + gray * dot(gray, c) * (1.0 - k);
}

void main() {
    vec2 p = (vUv * 2.0 - 1.0) * uAspect;
    float r = length(p);

    // Look slightly inwards, so that the previous frame flows out towards the edges.
    float zoom = 0.012 + 0.012 * uSound.x + 0.05 * uSound.w;
    float ripple = 0.006 * uSound.y * sin(r * 11.0 - uTime * 4.0);
    vec2 from = rotation(-0.004 - uTurnRate * 0.02) * p * (1.0 - zoom + ripple);
    vec3 previous = texture(uPrevious, from / uAspect * 0.5 + 0.5).rgb;
    previous = shiftHue(previous, 0.035 * uHueDrift);
    // The subtraction makes sure that 8 bit colors reach black in the end.
    previous = max(previous * mix(0.8, 0.965, uTrails) - 0.004, 0.0);

    vec4 seen = look(p, 0.0);
    vec3 fresh = seen.rgb * 0.55;

    // The waveform as a ring, mirrored six times.
    float a = zigzag(atan(p.y, p.x) / TAU * 12.0);
    float at = a * 63.0;
    int i = int(at);
    float wave = mix(uWave[i], uWave[min(i + 1, 63)], fract(at));
    float ring = abs(r - 0.62 - 0.2 * wave);
    vec3 tint = 0.5 + 0.5 * cos(uTime * 0.4 + r * 2.0 + vec3(0.0, 2.1, 4.2));
    fresh += tint * (0.008 / (ring + 0.008)) * min(uSound.x + uSound.y, 2.0) * 0.4;

    color = vec4(max(previous, fresh * step(0.001, uTrails)), 1.0);
}
"""

    const val SCREEN = HEADER + FOLD + """
in vec2 vUv;
out vec4 color;
uniform sampler2D uTrailTexture;
uniform float uTrails;
uniform float uPulse;
uniform vec3 uCenter;
uniform vec3 uEdge;
void main() {
    vec2 p = (vUv * 2.0 - 1.0) * uAspect;
    float r = length(p);
    vec4 seen = look(p, 0.0035 / fwidth(p.x));
    vec4 halo = glow(p);

    vec3 c = mix(uCenter, uEdge, smoothstep(0.0, 1.5, r));
    // Light passing through colored pieces tints a bright background, and spills over a dark one.
    float bright = dot(uCenter, vec3(0.333));
    c = mix(c + halo.rgb * 0.3, c * mix(vec3(1.0), halo.rgb / max(halo.a, 0.05), halo.a * 0.6), smoothstep(0.5, 0.8, bright));
    c += texture(uTrailTexture, vUv).rgb * uTrails * 0.85;
    c = c * (1.0 - seen.a) + seen.rgb;
    c += halo.rgb * 0.15 * (1.0 - bright);
    c *= mix(1.12, 1.45, smoothstep(0.5, 0.8, bright)) * (1.0 + 0.18 * uPulse);

    c *= 1.0 - 0.2 * smoothstep(0.8, 2.2, r);
    // Overexposed colors turn white instead of clipping to a different hue.
    float brightest = max(c.r, max(c.g, c.b));
    if (brightest > 1.0) c = mix(vec3(1.0), c / brightest, 1.0 / brightest);
    c += (hash(gl_FragCoord.xy + fract(uTime)) - 0.5) / 255.0;
    color = vec4(c, 1.0);
}
"""
}
