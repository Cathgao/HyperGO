package com.eggfine.hypergo.alive.gl

/** The series that HyperGO adds to those of Flyme. Coordinates start in the middle and are measured in widths. */
internal object OwnShaders {
    private const val PLANE = """
in vec2 vCoord; out vec4 color;
uniform vec2 uSize; uniform float uTime;
vec2 spin(vec2 p, float a) { float s = sin(a), c = cos(a); return vec2(c * p.x - s * p.y, s * p.x + c * p.y); }
"""

    /**
     * Four colours that run into each other like liquid. Slow noise pushes the plane twice, and folds of light lie on
     * top as on silk. uShape: scale, bend, sheen, light. uPool: middle, radius and turn; outside of it is black.
     */
    const val FLOW = Shaders.HEAD + Shaders.SIMPLEX + PLANE + """
uniform vec3 uOne, uTwo, uThree, uFour; uniform vec4 uShape, uPool;
void main() {
    float tall = uSize.y / uSize.x, t = uTime;
    // The colours move together with the pool.
    vec2 at = (vCoord - .5 - uPool.xy) * vec2(1., tall);
    vec2 p = spin(at, uPool.w) * uShape.x;
    vec2 slow = vec2(simplex(p * .55 + vec2(t * .045, 3.1)), simplex(p * .55 + vec2(7.7, -t * .038)));
    vec2 q = p + uShape.y * slow;
    vec2 quick = vec2(sin(q.y * 1.7 + t * .21 + slow.x * 1.5), cos(q.x * 1.5 - t * .17 + slow.y * 1.5));
    q += uShape.y * .55 * quick;
    float a = smoothstep(-.9, .9, sin(q.x * 1.35 + .6 * q.y + t * .05));
    float b = smoothstep(-.9, .9, sin(q.y * 1.15 - .45 * q.x + 1.9 - t * .04));
    // Mixed as light, which keeps opposite colours from turning grey.
    vec3 c = sqrt(mix(mix(uOne * uOne, uTwo * uTwo, a), mix(uThree * uThree, uFour * uFour, a), b));
    float fold = sin(q.x * 2.6 + q.y * 1.9 + 2. * slow.y + t * .08);
    c += (1. - c) * pow(.5 + .5 * fold, 4.) * uShape.z * .42;
    c *= 1. - uShape.z * .12 * pow(.5 - .5 * fold, 3.);
    float far = length(at) + .05 * slow.x + .03 * quick.y;
    // A small pool is soft all over, and a large one fills the screen.
    float solid = uPool.z * mix(.2, .75, clamp(uPool.z - 1., 0., 1.));
    color = vec4(c * uShape.w * (1. - smoothstep(solid, uPool.z, far)), 1.);
}
"""

    /**
     * Ribbons of light, one behind the other: sharp below, fading upwards, with a thin bright line on the edge.
     * uForm: how many, how far apart, thickness, height of the waves. uPlace: shift, height, turn, length of the waves.
     * uForce: how solid they are, and the line.
     */
    const val RIBBON = Shaders.HEAD + PLANE + """
uniform vec3 uTop, uFoot, uOne, uTwo, uThree; uniform vec4 uForm, uPlace; uniform vec2 uForce;
void main() {
    float tall = uSize.y / uSize.x, t = uTime;
    vec2 p = spin((vCoord - .5) * vec2(1., tall), uPlace.z);
    float x = p.x + uPlace.x;
    vec3 c = mix(uFoot, uTop, vCoord.y);
    for (int i = 0; i < 9; i++) {
        float n = float(i), here = clamp(uForm.x - n, 0., 1.);
        if (here <= 0.) break;
        float k = uForm.x > 1.001 ? clamp(n / (uForm.x - 1.), 0., 1.) : .5;
        float line = (uPlace.y + (.5 - k) * uForm.y) * tall + uForm.w * (sin(x * uPlace.w + t * .25 + n * .7)
            + .45 * sin(x * uPlace.w * 1.83 - t * .19 + n * 1.9) + .25 * sin(x * uPlace.w * .6 + t * .11 + n * 2.6));
        float off = p.y - line, thick = uForm.z * (.75 + .35 * sin(x * 2.1 + n * 1.3 + t * .13));
        vec3 tint = k < .5 ? mix(uOne, uTwo, k * 2.) : mix(uTwo, uThree, k * 2. - 1.);
        c = mix(c, tint, smoothstep(-.004, .004, off) * exp(-max(off, 0.) / max(thick, 1e-3)) * uForce.x * here);
        float gleam = .35 + .65 * (.5 + .5 * sin(x * 3.1 - t * .3 + n * 2.2));
        c = mix(c, mix(tint, vec3(1.), .65), exp(-abs(off) / .0035) * uForce.y * gleam * here);
    }
    color = vec4(c, 1.);
}
"""

    /** Brings a picture to the full size and breaks up the steps in it. */
    const val SHOW = Shaders.HEAD + Shaders.GRAIN + """
in vec2 vCoord; out vec4 color;
uniform sampler2D uPicture;
void main() {
    vec3 c = texture(uPicture, vCoord).rgb;
    color = vec4(c + grain(vCoord) * 1.5 / 255. * step(.002, max(c.r, max(c.g, c.b))), 1.);
}
"""
}
