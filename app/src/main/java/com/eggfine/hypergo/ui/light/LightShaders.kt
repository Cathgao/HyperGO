package com.eggfine.hypergo.ui.light

import org.intellij.lang.annotations.Language

/**
 * HyperGO's own light effects, in AGSL.
 *
 * All of them use the same coordinates: `p` is measured in widths of a phone screen, or of the card, with
 * y pointing down, so that a graphic keeps its shape whatever the height is. The graphics themselves are
 * signed distance fields: the state marks, the HyperGO logo and the digits of the version number.
 */
internal object LightShaders {
    @Language("AGSL")
    private const val SHAPES = """
uniform float2 uRes;
uniform float uTime;
uniform float2 uShift;
uniform float3 uAt;
uniform float2 uFade;
uniform float uDark;
uniform float3 uSurface;
uniform float4 uQuiet;
uniform float uShow;

float seg(float2 p, float2 a, float2 b) {
    float2 u = p - a;
    float2 v = b - a;
    return length(u - v * clamp(dot(u, v) / dot(v, v), 0.0, 1.0));
}

float chevron(float2 p) {
    p.y = abs(p.y);
    return seg(p, float2(0.17, 0.0), float2(0.0, 0.17));
}

// The open hexagon of the logo.
float hexagon(float2 p) {
    float d = seg(p, float2(0.081, -0.286), float2(-0.030, -0.350));
    d = min(d, seg(p, float2(-0.030, -0.350), float2(-0.333, -0.175)));
    d = min(d, seg(p, float2(-0.333, -0.175), float2(-0.333, 0.175)));
    d = min(d, seg(p, float2(-0.333, 0.175), float2(-0.030, 0.350)));
    return min(d, seg(p, float2(-0.030, 0.350), float2(0.081, 0.286)));
}

float arrows(float2 p) {
    return min(chevron(p - float2(-0.090, 0.0)), chevron(p - float2(0.140, 0.0)));
}

// Where it is dark, text needs a calm background: the light stays in one part of the picture.
float calm(float2 p) {
    return smoothstep(uQuiet.x, uQuiet.y, p.x) * (1.0 - smoothstep(uQuiet.z, uQuiet.w, p.y));
}

// Blends into the page below and adds a little noise, without which soft gradients show steps.
half4 finish(float3 col, float2 p, float2 xy) {
    float visible = 1.0 - smoothstep(uFade.x, uFade.y, p.y);
    col = mix(uSurface, clamp(col, 0.0, 1.0), visible);
    float a = fract(sin(dot(xy, float2(41.37, 289.11))) * 7919.13);
    float b = fract(sin(dot(xy.yx, float2(73.91, 157.43))) * 6151.77);
    return half4(half3(col + (a + b - 1.0) / 255.0), 1.0);
}
"""

    /** Turns a graphic; `uSpin` holds the cosine and the sine. Turned up, the arrows are a tree and the logo is a bowl. */
    @Language("AGSL")
    private const val SPIN = """
uniform float2 uSpin;

float2 spun(float2 q) { return float2(uSpin.x * q.x - uSpin.y * q.y, uSpin.y * q.x + uSpin.x * q.y); }
"""

    /** The three layers of the tree: where the tip is, how long the arms are and how thick. */
    @Language("AGSL")
    private const val TIERS = """
// Native paths replace just the arrow tiers, preserving the surrounding light and logo.
uniform float uArt;
uniform float3 uT0;
uniform float3 uT1;
uniform float3 uT2;

float3 tierOf(float i) { return i < 0.5 ? uT0 : (i < 1.5 ? uT1 : uT2); }

float tier(float2 q, float i) {
    float3 t = tierOf(i);
    q.y = abs(q.y);
    return seg(q, float2(t.x, 0.0), float2(t.x - t.y, t.y)) - t.z;
}
"""

    @Language("AGSL")
    private const val DIGITS = """
uniform float uLit;
uniform float uFlash;
uniform float uOpen;
uniform float uKick;
uniform float3 uEdge;
uniform float3 uFrom;
uniform float3 uTo;
uniform float uTurn;
uniform float3 uPop;
uniform float2 uTilt;
uniform float4 uSet;

const float STROKE = 0.043;

float arc(float2 p, float r, float middle, float reach) {
    float a = mod(atan(p.y, p.x) - middle + 3.14159265, 6.2831853) - 3.14159265;
    if (abs(a) < reach) return abs(length(p) - r);
    float2 u = r * float2(cos(middle + reach), sin(middle + reach));
    float2 w = r * float2(cos(middle - reach), sin(middle - reach));
    return min(length(p - u), length(p - w));
}

float ring(float2 p, float2 c, float r) {
    return abs(length(p - c) - r);
}

float six(float2 p) {
    return min(ring(p, float2(0.0, 0.24), 0.26), seg(p, float2(0.120, -0.5), float2(-0.226, 0.112)));
}

// Distance to the middle of the stroke. A digit is one unit tall.
float digit(float2 p, float n) {
    if (n < 0.5) return abs(seg(p, float2(0.0, -0.24), float2(0.0, 0.24)) - 0.26);
    if (n < 1.5) {
        return min(
            seg(p, float2(0.075, -0.5), float2(0.075, 0.5)),
            seg(p, float2(0.075, -0.5), float2(-0.135, -0.325))
        );
    }
    if (n < 2.5) {
        float foot = min(
            seg(p, float2(0.199, -0.073), float2(-0.255, 0.5)),
            seg(p, float2(-0.255, 0.5), float2(0.265, 0.5))
        );
        return min(arc(p - float2(0.0, -0.24), 0.26, -1.2217, 1.9199), foot);
    }
    if (n < 3.5) {
        return min(
            arc(p - float2(0.0, -0.26), 0.24, -0.62, 2.19),
            arc(p - float2(0.0, 0.24), 0.26, 0.62, 2.19)
        );
    }
    if (n < 4.5) {
        float d = min(
            seg(p, float2(0.095, -0.5), float2(-0.275, 0.200)),
            seg(p, float2(-0.275, 0.200), float2(0.275, 0.200))
        );
        return min(d, seg(p, float2(0.095, -0.5), float2(0.095, 0.5)));
    }
    if (n < 5.5) {
        float d = min(
            seg(p, float2(0.215, -0.5), float2(-0.165, -0.5)),
            seg(p, float2(-0.165, -0.5), float2(-0.200, 0.0))
        );
        return min(d, arc(p - float2(-0.010, 0.215), 0.285, 0.1525, 2.4475));
    }
    if (n < 6.5) return six(p);
    if (n < 7.5) {
        return min(
            seg(p, float2(-0.255, -0.5), float2(0.255, -0.5)),
            seg(p, float2(0.255, -0.5), float2(-0.060, 0.5))
        );
    }
    if (n < 8.5) return min(ring(p, float2(0.0, -0.265), 0.235), ring(p, float2(0.0, 0.235), 0.265));
    return six(-p);
}

// One digit of the version number. It comes out of the logo while grow goes from 0 to 1.
float digitAt(float2 p, float x, float grow, float depth, float from, float to) {
    if (grow < 0.02) return 9.0;
    float2 home = float2(uSet.x + x * uSet.z, uSet.y) + uTilt * depth;
    float2 c = mix(uAt.xy, home, clamp(grow, 0.0, 1.0));
    float s = uSet.z * grow;
    float2 q = (p - c) / s / uSet.w;
    float d = digit(q, from);
    if (from != to) d = mix(d, digit(q, to), uTurn) - 0.10 * sin(3.14159 * uTurn);
    return (d * uSet.w - STROKE) * s;
}

float dotAt(float2 p, float x, float grow, float depth) {
    if (grow < 0.02) return 9.0;
    float2 home = float2(uSet.x + x * uSet.z, uSet.y + (0.5 * uSet.w - 0.010) * uSet.z) + uTilt * depth;
    return length(p - mix(uAt.xy, home, clamp(grow, 0.0, 1.0))) - 0.053 * uSet.z * grow;
}

// How far along the six edges the light has got: its glow and its bright core.
float2 litEdges(float2 q, float px) {
    float glow = 0.0;
    float core = 0.0;
    for (int i = 0; i < 6; i++) {
        float n = float(i);
        float part = clamp(uLit - n, 0.0, 1.0);
        if (part > 0.0) {
            float a = 0.5236 + n * 1.0472;
            float b = a + 1.0472;
            float2 u = float2(cos(a), sin(a));
            float2 w = float2(cos(b), sin(b));
            float d = seg(q, u, mix(u, w, part));
            core = max(core, 1.0 - smoothstep(0.112, 0.112 + px, d));
            glow = max(glow, exp(-max(d - 0.11, 0.0) * 6.0));
        }
    }
    return float2(glow, core);
}
"""

    /**
     * Refracted light: sheets of glass move forward behind a graphic that is glass itself.
     * What follows has to define `part`, `thickness`, `facing`, `tone`, `lean`, `sheen` and `halo`.
     */
    @Language("AGSL")
    private const val REFRACTION = """
uniform float4 uTip;
uniform float uGap;
uniform float3 uBase;
uniform float3 uNear;
uniform float3 uFar;
uniform float3 uSkyNear;
uniform float3 uSkyFar;
uniform float3 uInk;

const float2 SUN = float2(0.86, 0.51);

float front(float2 p, float r, float g) {
    float y = p.y - uTip.y;
    return p.x - uTip.x + uTip.z * g * (sqrt(y * y + r * r) - r) + uTip.w * y;
}

float2 pane(float s, float soft) {
    float f = fract(s);
    float cut = 1.0 - smoothstep(1.0 - soft, 1.0, f);
    float rim = smoothstep(max(0.0, 1.0 - soft * 2.2 - 0.02), 1.0 - soft * 0.98, f);
    return float2(f * f * cut, rim * cut);
}

float3 scene(float2 p) {
    float sway = 0.030 * sin(p.y * 3.1 + uTime * 0.23) + 0.022 * sin(p.x * 2.3 - uTime * 0.31 + p.y * 1.7);
    float far = clamp(length((p - uTip.xy) * float2(0.75, 0.62)), 0.0, 1.0);
    float soft = mix(0.05, 0.62, smoothstep(0.06, 0.62, far));
    float s = (front(p, 0.10, 1.0) + sway) / uGap - uTime * 0.040;
    float2 a = pane(s, soft);
    float2 b = pane((front(p, 0.34, 0.76) + sway * 1.8) / (uGap * 1.8043) - uTime * 0.026 - 0.35, min(1.0, soft + 0.30));
    float beam = exp(-2.6 * far * far);
    float lit = (a.x * 0.62 + b.x * 0.55) * (0.35 + 0.65 * beam);
    float rim = a.y * beam;
    float3 tint = mix(uSkyNear, uSkyFar, clamp(0.5 + 0.9 * (p.y - uTip.y) - 0.35 * (p.x - uTip.x) + 0.25 * b.x, 0.0, 1.0));
    if (uDark > 0.5) {
        return uBase + (tint * lit * 0.70 + uInk * rim * 0.15) * mix(0.20, 1.0, calm(p));
    }
    float f = fract(s);
    float shade = exp(-f * uGap / mix(0.05, 0.16, far)) * smoothstep(0.0, 0.02, f) * beam;
    float3 col = mix(uBase, tint, clamp(lit * 0.80, 0.0, 1.0));
    col = mix(col, mix(tint, uSkyNear * 0.62, 0.55), shade * 0.22);
    return mix(col, float3(1.0), rim * 0.80);
}

float3 sheet(float3 col, float2 p, float i) {
    bool dark = uDark > 0.5;
    float d = part(p, i);
    // As far as the glow or the shadow reaches.
    if (d > (dark ? 0.24 : 0.12)) return col;
    float e = 0.003;
    float2 n = normalize(float2(part(p + float2(e, 0.0), i) - d, part(p + float2(0.0, e), i) - d) + 1e-6);
    float px = 0.9 / uRes.x;
    float side = dot(n, facing(p, i));
    float inside = 1.0 - smoothstep(-px, px, d);
    float3 hue = mix(uNear, uFar, clamp(tone(p, i), 0.0, 1.0));
    if (dark) {
        col += hue * exp(-max(d, 0.0) / 0.045) * 0.30 * max(side, 0.0) * (1.0 - inside) * halo(i);
    } else {
        float shadow = 1.0 - smoothstep(-0.030, 0.075, part(p - SUN * 0.040, i));
        col = mix(col, uNear * 0.62, shadow * 0.20 * (1.0 - inside));
    }
    if (inside <= 0.0) return col;
    float w = thickness(i);
    float m = clamp((d + w) / w, 0.0, 1.0);
    float u = clamp(0.5 + 0.5 * side * m + lean(p, i), 0.0, 1.0);
    float line = 1.0 - smoothstep(0.7 * px, 2.4 * px, abs(d + 1.4 * px));
    float3 bent = scene(p - n * m * m * 0.030);
    float3 g;
    if (dark) {
        g = mix(bent, col, 0.5) * 0.75 + hue * (0.15 + 1.05 * u * u * u);
        g += uInk * line * (0.16 + 0.84 * smoothstep(-0.2, 0.9, side));
    } else {
        g = mix(mix(bent, col, 0.5), float3(1.0), 0.30);
        g = mix(g, hue, 0.16 + 0.80 * smoothstep(0.05, 1.0, u));
        g = mix(g, float3(1.0), line * (0.50 + 0.45 * abs(side)));
    }
    g = mix(g, float3(1.0), sheen(p, i) * (dark ? 0.10 : 0.34));
    return mix(col, g, inside);
}
"""

    /** Flowing colour: four colours that run into each other like silk. */
    @Language("AGSL")
    private const val SILK = """
uniform float3 uA;
uniform float3 uB;
uniform float3 uC;
uniform float3 uD;
uniform float uTall;
uniform float2 uFold;

float3 silk(float2 p) {
    float t = uTime * 0.22;
    float2 n = float2(p.x, p.y / uTall);
    float2 q = n * uFold.x;
    q += 0.42 * float2(sin(q.y * 1.9 + t * 1.1 + 0.6), cos(q.x * 1.7 - t * 0.9 + 2.1));
    q += 0.27 * float2(sin(q.y * 2.7 - t * 1.3 + 1.9), cos(q.x * 3.1 + t * 1.2 + 0.4));
    float2 w = (q - n * uFold.x) * 0.42;
    float a = smoothstep(0.02, 0.98, n.x + w.x);
    float b = smoothstep(0.05, 0.95, n.y + w.y);
    float3 c = mix(mix(uA, uB, a), mix(uC, uD, a), b);
    float fold = 0.5 + 0.5 * sin(q.x * 2.4 + q.y * 3.0 + t * 0.8);
    fold *= fold;
    if (uDark > 0.5) return c * (0.62 + 0.75 * uFold.y * fold) * mix(0.40, 1.0, calm(p));
    return mix(c, float3(1.0), min(0.34 * uFold.y, 1.0) * fold);
}

float3 inkColor() {
    return mix(float3(1.0), mix(uA, uB, 0.6) * 2.2, uDark * 0.35);
}
"""

    /** The state of the module in refracted light. `uForm` holds the marks to turn from and to. */
    @Language("AGSL")
    const val REFRACT_STATE = SHAPES + """
uniform float2 uForm;
uniform float uMix;

float markPart(float2 p, float form, float i) {
    if (form < 0.5) return chevron(p - float2(i < 0.5 ? -0.225 : 0.005, 0.0)) - 0.066;
    if (form < 1.5) {
        float d = i < 0.5 ? seg(p, float2(0.0, -0.195), float2(0.0, 0.020)) : length(p - float2(0.0, 0.195));
        return d - 0.066;
    }
    if (form < 2.5) {
        float x = i < 0.5 ? -0.105 : 0.105;
        return seg(p, float2(x, -0.175), float2(x, 0.175)) - 0.066;
    }
    if (form < 3.5) {
        float d = i < 0.5
            ? seg(p, float2(-0.160, 0.160), float2(0.160, -0.160))
            : seg(p, float2(-0.160), float2(0.160));
        return d - 0.066;
    }
    return i < 0.5 ? hexagon(p) - 0.042 : arrows(p) - 0.052;
}

float part(float2 p, float i) {
    float2 q = (p - uAt.xy) / uAt.z;
    return mix(markPart(q, uForm.x, i), markPart(q, uForm.y, i), uMix) * uAt.z;
}

float formThickness(float form, float i) {
    return form > 3.5 ? (i < 0.5 ? 0.042 : 0.052) : 0.066;
}

float thickness(float i) {
    return mix(formThickness(uForm.x, i), formThickness(uForm.y, i), uMix) * uAt.z;
}

float2 formFacing(float2 p, float form) {
    float y = p.y - uAt.y;
    return (form < 0.5 || form > 3.5) ? float2(0.707, 0.707 * y / (abs(y) + 0.012)) : float2(0.86, 0.51);
}

float2 facing(float2 p, float i) {
    return normalize(mix(formFacing(p, uForm.x), formFacing(p, uForm.y), uMix) + 1e-6);
}

float tone(float2 p, float i) { return 0.45 + 1.1 * (p.y - uAt.y) / uAt.z; }
float lean(float2 p, float i) { return 0.0; }
float sheen(float2 p, float i) { return 0.0; }
float halo(float i) { return uForm.x > 3.5 && i < 0.5 ? 0.25 : 1.0; }
""" + REFRACTION + """
half4 main(float2 xy) {
    float2 p = xy / uRes.x;
    p += uShift;
    if (p.y > uFade.y) return half4(half3(uSurface), 1.0);
    float3 col = scene(p);
    if (uShow > 0.0) col = mix(col, sheet(sheet(col, p, 0.0), p, 1.0), uShow);
    return finish(col, p, xy);
}
"""

    /** The logo and a mark on flowing colour. Follows the definitions of `logo`, `mark` and `core`, half the width of its lines. */
    @Language("AGSL")
    private const val FLOW_MAIN = """
half4 main(float2 xy) {
    float2 p = xy / uRes.x;
    p += uShift;
    if (p.y > uFade.y) return half4(half3(uSurface), 1.0);
    float3 back = silk(p);
    if (uShow <= 0.0) return finish(back, p, xy);
    float3 col = back;
    float2 g = (p - uAt.xy) / uAt.z;
    float px = 1.0 / (uRes.x * uAt.z);
    float h = logo(g);
    float m = mark(g);
    float inHex = 1.0 - smoothstep(-px, px, h - 0.040);
    float inMark = 1.0 - smoothstep(-px, px, m);
    float lift = clamp(0.62 - 0.75 * g.y, 0.0, 1.0);
    if (uDark < 0.5) {
        float shadow = 1.0 - smoothstep(-0.03, 0.085, mark(g - float2(0.014, 0.030)));
        col = mix(col, mix(uA, uB, 0.5) * 0.62, 0.26 * shadow * (1.0 - inMark));
    }
    float hexLine = 1.0 - smoothstep(0.6 * px, 2.0 * px, abs(h));
    float markLine = 1.0 - smoothstep(0.6 * px, 2.2 * px, abs(m + core()));
    float rim = 1.0 - smoothstep(0.6 * px, 2.6 * px, abs(m + 1.6 * px));
    float3 ink = inkColor();
    bool dark = uDark > 0.5;
    col = mix(col, ink, inHex * (dark ? 0.10 : 0.34) * (0.65 + 0.5 * lift));
    col = mix(col, ink, inMark * (dark ? 0.42 : 0.66) * (0.72 + 0.42 * lift));
    float lines = hexLine * inHex * 0.35 + markLine * inMark * (dark ? 0.34 : 0.5) + rim * inMark * (dark ? 0.42 : 0.55) * lift;
    col = mix(col, ink, clamp(lines, 0.0, 1.0));
    return finish(mix(back, col, uShow), p, xy);
}
"""

    /** The state of the module on flowing colour. */
    @Language("AGSL")
    const val FLOW_STATE = SHAPES + SILK + """
uniform float2 uForm;
uniform float uMix;

float markOf(float2 p, float form) {
    if (form < 0.5 || form > 3.5) return arrows(p);
    p.x -= 0.075;
    if (form < 1.5) return min(seg(p, float2(0.0, -0.185), float2(0.0, 0.035)), length(p - float2(0.0, 0.190)));
    if (form < 2.5) return seg(float2(abs(p.x), p.y), float2(0.095, -0.165), float2(0.095, 0.165));
    return seg(abs(p), float2(0.0), float2(0.150));
}

float mark(float2 p) { return mix(markOf(p, uForm.x), markOf(p, uForm.y), uMix) - 0.056; }

float logo(float2 g) { return hexagon(g); }
float core() { return 0.056; }
""" + FLOW_MAIN

    /** The arrows in refracted light, which turn up and become a Christmas tree. `uHex` is for the logo around them. */
    @Language("AGSL")
    const val REFRACT_FESTIVE = SHAPES + SPIN + TIERS + """
uniform float uHex;

float part(float2 p, float i) {
    float2 q = spun((p - uAt.xy) / uAt.z);
    return (i > 2.5 ? hexagon(q) - 0.042 : tier(q, i)) * uAt.z;
}

float thickness(float i) { return (i > 2.5 ? 0.042 : tierOf(i).z) * uAt.z; }

float2 facing(float2 p, float i) {
    float y = spun(p - uAt.xy).y;
    float2 f = normalize(float2(0.707, 0.707 * y / (abs(y) + 0.012)));
    return float2(uSpin.x * f.x + uSpin.y * f.y, uSpin.x * f.y - uSpin.y * f.x);
}

float tone(float2 p, float i) { return 0.45 + 1.1 * (p.y - uAt.y) / uAt.z; }
float lean(float2 p, float i) { return 0.0; }
float sheen(float2 p, float i) { return 0.0; }
float halo(float i) { return i > 2.5 ? 0.25 : 1.0; }
""" + REFRACTION + """
half4 main(float2 xy) {
    float2 p = xy / uRes.x;
    p += uShift;
    if (p.y > uFade.y) return half4(half3(uSurface), 1.0);
    float3 back = scene(p);
    if (uShow <= 0.0) return finish(back, p, xy);
    float3 col = back;
    if (uHex > 0.0) col = mix(col, sheet(col, p, 3.0), uHex);
    if (uArt <= 0.0) col = sheet(sheet(sheet(col, p, 0.0), p, 1.0), p, 2.0);
    return finish(mix(back, col, uShow), p, xy);
}
"""

    /** The logo on flowing colour, turned up with a tree in it. */
    @Language("AGSL")
    const val FLOW_FESTIVE = SHAPES + SILK + SPIN + TIERS + """
float mark(float2 g) {
    if (uArt > 0.0) return 9.0;
    float2 q = spun(g);
    return min(tier(q, 0.0), min(tier(q, 1.0), tier(q, 2.0)));
}

float logo(float2 g) { return hexagon(spun(g)); }
float core() { return uT0.z; }
""" + FLOW_MAIN

    /** The logo in refracted light, which opens to let the version number out. */
    @Language("AGSL")
    const val REFRACT_VERSION = SHAPES + SPIN + DIGITS + """
float zoom() { return pow(22.0, uOpen * uOpen); }

// 0 to 2 are the digits, 3 and 4 the dots between them, 5 is the hexagon and 6 the arrows.
float part(float2 p, float i) {
    if (i < 0.5) return digitAt(p, -0.410, uPop.x, 0.4, uFrom.x, uTo.x);
    if (i < 1.5) return digitAt(p, -0.064, uPop.y, 0.7, uFrom.y, uTo.y);
    if (i < 2.5) return digitAt(p, 0.334, uPop.z, 1.0, uFrom.z, uTo.z);
    if (i < 3.5) return dotAt(p, -0.270, uPop.y, 0.55);
    if (i < 4.5) return dotAt(p, 0.133, uPop.z, 0.85);
    if (i < 5.5) {
        float s = uAt.z * zoom();
        return (hexagon(spun(p - mix(uAt.xy, float2(0.5, 1.0), uOpen * uOpen * uOpen)) / s) - 0.042) * s;
    }
    float2 q = spun(p - uAt.xy) / uAt.z;
    q.x -= uKick;
    return (arrows(q) - 0.052) * uAt.z;
}

float isNumber(float i) { return step(i, 4.5); }

float thickness(float i) {
    if (i < 2.5) return 0.62 * STROKE * uSet.z;
    if (i < 4.5) return 0.62 * 0.053 * uSet.z;
    return i < 5.5 ? 0.042 * uAt.z * zoom() : 0.052 * uAt.z;
}

float2 facing(float2 p, float i) {
    if (i < 4.5) return float2(0.86, 0.51);
    float y = spun(p - uAt.xy).y;
    float2 f = float2(0.707, 0.707 * y / (abs(y) + 0.012));
    return float2(uSpin.x * f.x + uSpin.y * f.y, uSpin.x * f.y - uSpin.y * f.x);
}

float tone(float2 p, float i) {
    return i < 4.5 ? 0.5 + 0.9 * (p.y - uSet.y) / uSet.z : 0.45 + 1.1 * (p.y - uAt.y) / uAt.z;
}

float across(float2 p) { return (p.x - 0.5) * 0.86 + (p.y - 0.56) * 0.51; }

float lean(float2 p, float i) {
    return isNumber(i) * (0.10 + 0.34 * across(p) + 0.10 * (p.y - uSet.y) / uSet.z);
}

// A band of light that crosses the digits now and then.
float sheen(float2 p, float i) {
    float d = (across(p) - fract(uTime * 0.055) * 3.4 + 1.0) / 0.060;
    return isNumber(i) * exp(-d * d);
}

float halo(float i) { return i > 4.5 && i < 5.5 ? 0.25 : 1.0; }
""" + REFRACTION + """
half4 main(float2 xy) {
    float2 p = xy / uRes.x;
    p += uShift;
    if (p.y > uFade.y) return half4(half3(uSurface), 1.0);
    float3 col = scene(p);
    if (uPop.x > 0.02 || uPop.y > 0.02 || uPop.z > 0.02) {
        col = sheet(col, p, 2.0);
        col = sheet(col, p, 4.0);
        col = sheet(col, p, 1.0);
        col = sheet(col, p, 3.0);
        col = sheet(col, p, 0.0);
    }
    if (uOpen < 0.95) col = sheet(col, p, 5.0);
    if (uOpen < 0.999 && uKick < 2.0) col = sheet(col, p, 6.0);
    if (uOpen < 0.999 && uLit > 0.0) {
        float s = 0.350 * uAt.z * zoom();
        float away = uOpen * uOpen * uOpen;
        float2 q = spun(p - mix(uAt.xy, float2(0.5, 1.0), away)) + float2(0.030 * uAt.z * (1.0 - away), 0.0);
        float2 lit = litEdges(q / s, 1.5 / uRes.x / s);
        float leaving = 1.0 - smoothstep(0.02, 0.55, uOpen);
        float glow = lit.x * (0.34 + 0.50 * uFlash) * leaving * (1.0 - lit.y);
        float core = lit.y * leaving;
        if (uDark > 0.5) {
            col += uEdge * glow * 0.9;
            col = mix(col, mix(uEdge, float3(1.0), 0.35 + 0.45 * uFlash), core);
        } else {
            col = mix(col, uEdge, glow * 0.62);
            col = mix(col, mix(uEdge, float3(1.0), 0.22 + 0.50 * uFlash), core);
        }
    }
    return finish(col, p, xy);
}
"""

    /** The logo on flowing colour, which opens to let the version number out. */
    @Language("AGSL")
    const val FLOW_VERSION = SHAPES + SPIN + DIGITS + SILK + """
float mark(float2 p) {
    float2 q = spun(p - uAt.xy) / uAt.z;
    q.x -= uKick;
    float d = (arrows(q) - 0.056) * uAt.z;
    if (uPop.x > 0.02) {
        d = min(d, digitAt(p, -0.410, uPop.x, 0.4, uFrom.x, uTo.x));
        d = min(d, digitAt(p, -0.064, uPop.y, 0.7, uFrom.y, uTo.y));
        d = min(d, digitAt(p, 0.334, uPop.z, 1.0, uFrom.z, uTo.z));
        d = min(d, min(dotAt(p, -0.270, uPop.y, 0.55), dotAt(p, 0.133, uPop.z, 0.85)));
    }
    return d;
}

half4 main(float2 xy) {
    float2 p = xy / uRes.x;
    p += uShift;
    if (p.y > uFade.y) return half4(half3(uSurface), 1.0);
    float3 col = silk(p);
    float px = 1.0 / uRes.x;
    float open = uOpen * uOpen * (3.0 - 2.0 * uOpen);
    float s = uAt.z * mix(1.0, 2.9, open);
    float2 c = mix(uAt.xy, float2(0.5, uSet.y), open);
    float h = hexagon(spun(p - c) / s) * s;
    float m = mark(p);
    float inHex = 1.0 - smoothstep(-px, px, h - 0.040 * s);
    float inMark = 1.0 - smoothstep(-px, px, m);
    float lift = clamp(0.62 - 0.9 * (p.y - uSet.y) / 0.5, 0.0, 1.0);
    bool dark = uDark > 0.5;
    if (!dark) {
        float shadow = 1.0 - smoothstep(-0.012, 0.034, mark(p - float2(0.006, 0.012)));
        col = mix(col, mix(uA, uB, 0.5) * 0.62, 0.26 * shadow * (1.0 - inMark));
    }
    float hexLine = 1.0 - smoothstep(0.6 * px, 2.0 * px, abs(h));
    float rim = 1.0 - smoothstep(0.6 * px, 2.6 * px, abs(m + 1.6 * px));
    float3 ink = inkColor();
    float fading = mix(1.0, 0.55, open);
    col = mix(col, ink, inHex * (dark ? 0.10 : 0.34) * fading * (0.65 + 0.5 * lift));
    col = mix(col, ink, inMark * (dark ? 0.42 : 0.70) * (0.72 + 0.42 * lift));
    float lines = hexLine * inHex * 0.35 * fading + rim * inMark * (dark ? 0.42 : 0.55) * (0.35 + 0.65 * lift);
    col = mix(col, ink, clamp(lines, 0.0, 1.0));
    if (uLit > 0.0 && uOpen < 0.9) {
        float r = 0.350 * s;
        float2 lit = litEdges((spun(p - c) + float2(0.030, 0.0) * s) / r, 1.5 * px / r);
        float leaving = 1.0 - smoothstep(0.02, 0.65, uOpen);
        float glow = lit.x * (0.34 + 0.50 * uFlash) * leaving * (1.0 - lit.y);
        float core = lit.y * leaving;
        if (dark) {
            col += uEdge * glow * 0.7;
            col = mix(col, mix(uEdge, float3(1.0), 0.35 + 0.45 * uFlash), core);
        } else {
            col = mix(col, float3(1.0), glow * 0.75);
            col = mix(col, float3(1.0), core * 0.94);
        }
    }
    return finish(col, p, xy);
}
"""
}
