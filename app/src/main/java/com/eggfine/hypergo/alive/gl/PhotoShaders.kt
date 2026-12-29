package com.eggfine.hypergo.alive.gl

/** Everything the photo wallpaper does to a photo. Coordinates start at the bottom left. */
internal object PhotoShaders {
    /** The original takes some light and contrast away at night. */
    private const val NIGHT = """
uniform float uNight;
vec3 night(vec3 c) { return (c * (1. - .3 * uNight) - .5) * (1. - .1 * uNight) + .5; }
"""

    /** Cuts the visible part out of the photo, whose first row is the top one. */
    const val CROP = Shaders.HEAD + """
in vec2 vCoord; out vec4 color;
uniform sampler2D uPicture; uniform vec4 uPart; uniform float uLight;
void main() { color = vec4(texture(uPicture, uPart.xy + vec2(vCoord.x, 1. - vCoord.y) * uPart.zw).rgb * uLight, 1.); }
"""

    const val FILL = Shaders.HEAD + "out vec4 color; uniform vec3 uColor; void main() { color = vec4(uColor, 1.); }"

    /** Shows a layer. uHole cuts it to a circle: middle in widths, radius, and height by width. */
    const val SHOW = Shaders.HEAD + NIGHT + """
in vec2 vCoord; out vec4 color;
uniform sampler2D uPicture; uniform float uAlpha, uLight; uniform vec4 uHole;
void main() {
    float a = uAlpha;
    if (uHole.z > 0.) a *= 1. - smoothstep(uHole.z - .002, uHole.z, distance(vec2(vCoord.x, vCoord.y * uHole.w), uHole.xy));
    color = vec4(night(texture(uPicture, vCoord).rgb * uLight), a);
}
"""

    /**
     * Upright glass rods that bend the photo sideways. uWave makes the rods wavy. The glass opens from
     * the middle of the screen, and its front is a thin line of its own.
     */
    const val RODS = Shaders.HEAD + """
in vec2 vCoord; out vec4 color;
uniform sampler2D uPicture; uniform float uShown, uWidth, uPitch, uFront, uWave; uniform vec2 uForce;
void main() {
    vec2 at = (vCoord - .5) * uShown + .5;
    float sway = uWave * sin((1. - vCoord.y) * 40.), off = abs(vCoord.x - .5 - sway);
    float ahead = 1. - off / (.5 + uWave) - uFront;
    vec2 bend = vec2(0.);
    if (ahead > 0.) {
        float across = mod(vCoord.x - .5 + uWidth * .5 - sway, uPitch) / uWidth, side = 2.;
        if (ahead <= .01) side = abs(ahead - .005);
        else if (across <= 1.) {
            float t = across * across * across;
            if (uWave > 0.) side = abs(t - .5) * 2.;
            else { side = abs(t - .7); if (side >= .07) side /= t < .7 ? .7 : .3; }
        }
        if (side <= 1.) { float x = 1. - 2. * sqrt(side); bend = vec2(x, uWave > 0. ? x : 0.) * uForce; }
    }
    color = vec4(texture(uPicture, clamp(at + bend, 0., 1.)).rgb, 1.);
}
"""

    /** Rough glass that spreads over the photo in the shape of clouds. */
    const val FROST = Shaders.HEAD + """
in vec2 vCoord; out vec4 color;
uniform sampler2D uPicture, uGrain, uCloud; uniform vec2 uTile, uOffset; uniform float uFlat, uFront, uPush;
float rough(vec2 at) { return max(texture(uGrain, at).r, uFlat); }
void main() {
    vec2 down = vec2(vCoord.x, 1. - vCoord.y), at = vCoord;
    if (texture(uCloud, down * vec2(.5, .88) + uOffset).r > uFront + .05) {
        vec2 grain = down * uTile;
        float here = rough(grain), next = .571 / 512.;
        vec2 push = vec2(rough(grain - vec2(next, 0.)) - here, rough(grain - vec2(0., next)) - here) * uPush;
        at = clamp(vCoord + vec2(push.x, -push.y), 0., 1.);
    }
    color = vec4(texture(uPicture, at).rgb, 1.);
}
"""

    /**
     * A ball of glass. uLens: middle in widths from the bottom left, radius, bend. The photo inside
     * turns, and a shadow lies on the side away from the light.
     */
    const val LENS = Shaders.HEAD + NIGHT + """
in vec2 vCoord; out vec4 color;
uniform sampler2D uPicture; uniform vec4 uLens; uniform vec2 uTurn, uShadow; uniform float uTall, uSink, uDepth;
void main() {
    vec2 r = vec2(vCoord.x, vCoord.y * uTall) - uLens.xy;
    float far = length(r);
    if (far > uLens.z) { color = vec4(0., 0., 0., 1.); return; }
    vec2 p = r * (2. - uLens.w * far * far) / (4. * min(uLens.z, .5));
    p.y += uSink;
    p = vec2(uTurn.y * p.x - uTurn.x * p.y, uTurn.x * p.x + uTurn.y * p.y);
    p.y -= uSink;
    vec3 c = texture(uPicture, vec2(.5 + p.x, .5 + p.y / uTall)).rgb;
    c = mix(vec3(dot(c, vec3(.2125, .7154, .0721))), c, 1. + .5 * uDepth);
    vec2 q = vec2(uShadow.y * r.x - uShadow.x * r.y, uShadow.x * r.x + uShadow.y * r.y) / (2. * uLens.z);
    float away = distance(q, vec2(.5));
    float shade = .2 * clamp((away - .5) * 4., 0., 1.) + .36 * clamp((away - .75) * 4., 0., 1.) + .24 * clamp((away - 1.) / .207, 0., 1.);
    c = night(c * (1. - shade * uDepth));
    color = vec4(c * (1. - smoothstep(uLens.z - .002, uLens.z, far)), 1.);
}
"""

    const val CLIP_VERTEX = Shaders.HEAD + """
in vec3 aPosition; in vec2 aCoord;
uniform vec4 uPlace; uniform vec2 uTurn, uContent; uniform float uTall;
out vec2 vClip, vPhoto;
void main() {
    vClip = aCoord;
    vPhoto = (aCoord - .5) * uContent + .5;
    // A square in widths around its own middle.
    vec2 p = (aCoord - .5) * uPlace.z;
    p = vec2(uTurn.y * p.x - uTurn.x * p.y, uTurn.x * p.x + uTurn.y * p.y);
    gl_Position = vec4((p.x + uPlace.x) * 2., (p.y / uTall + uPlace.y) * 2., 0., 1.);
}
"""

    /** The film only says what to show where: green for the photo, red for its main colour, blue for white. */
    const val CLIP_FRAGMENT = "#version 300 es\n#extension GL_OES_EGL_image_external_essl3 : require\nprecision highp float;\n" + NIGHT + """
in vec2 vClip, vPhoto; out vec4 color;
uniform samplerExternalOES uFilm; uniform sampler2D uStart, uPicture, uHome; uniform mat4 uMatrix;
uniform vec3 uMain; uniform float uMoving, uOpen, uLock;
void main() {
    vec3 part = uMoving > .5 ? texture(uFilm, (uMatrix * vec4(vClip, 0., 1.)).xy).rgb
        : texture(uStart, vec2(vClip.x, 1. - vClip.y)).rgb;
    part = mix(part, vec3(0., 1., 0.), uOpen);
    vec2 at = clamp(vPhoto, 0., 1.);
    vec3 photo = texture(uPicture, at).rgb;
    if (uLock < 1.) photo = mix(texture(uHome, at).rgb, photo, uLock);
    vec3 c = mix(mix(uMain * part.r, vec3(1.), part.b), photo, part.g);
    color = vec4(night(c), 1.);
}
"""

    private const val HOME = Shaders.HEAD + Shaders.SIMPLEX + Shaders.GRAIN + """
in vec2 vCoord; out vec4 color;
uniform vec3 uOne, uTwo, uThree; uniform vec2 uSize; uniform float uTime;
vec2 spin(vec2 p, float a) { float s = sin(a), c = cos(a); return vec2(c * p.x - s * p.y, s * p.x + c * p.y); }
"""

    /**
     * Wide folds of colour like bent paper: sharp on one side, soft on the other. uKind 0 shows all
     * three colours, 1 leaves most of the screen to the first one.
     */
    const val FOLDS = HOME + """
uniform float uKind;
float fold(float d, float soft) { return smoothstep(-.03, .05, d) * exp(-max(d, 0.) / soft); }
void main() {
    vec2 p = vCoord;
    p *= 1. + simplex(vec2(p.x * .5, p.y * 2. + uTime * .1)) * mix(.2, .08, uKind);
    vec3 c;
    if (uKind < .5) {
        float rise = p.y - .24 - .3 * p.x - .1 * sin(p.x * 3.4 + .4);
        float third = .95 * fold(rise, .34) + .5 * smoothstep(.62, 1.1, p.y + .2 * p.x);
        float bowl = .92 - p.y + .25 * p.x * p.x - .1 * sin(p.x * 4. + 1.2);
        float second = .8 * fold(bowl, .3) * (1. - .7 * exp(-pow((p.x - .42) * 6., 2.))) + .35 * smoothstep(.4, 0., p.y);
        c = mix(mix(uOne, uTwo, clamp(second, 0., 1.)), uThree, clamp(third, 0., 1.));
    } else {
        vec2 lobe = (p - vec2(.92, .48)) * vec2(1.5, 2.6);
        float third = .62 * exp(-dot(lobe, lobe) * 1.6) + .22 * exp(-pow(p.x * 7., 2.)) * smoothstep(.1, .5, p.y);
        c = mix(uOne, uThree, clamp(third, 0., 1.));
    }
    color = vec4(c + grain(vCoord) / 255., 1.);
}
"""

    /** Four colours that wander and pull at every point by their distance. */
    const val DRIFT = HOME + """
uniform vec2 uPoint[4];
void main() {
    vec2 p = vec2(vCoord.x, 1. - vCoord.y);
    float x = (p.x + .1 * sin(p.y * 2. + uTime * .5)) * (1. + .3 * simplex(vec2(p.x + uTime * .05, p.y)));
    float y = p.y + .1 * sin(x * 6.28 + 1.34) + .025 * sin(x * 31.4 + 3.21) + .015 * abs(sin(x * 125.6 + 1.79));
    vec4 pull;
    for (int i = 0; i < 4; i++) { vec2 d = vec2(x, y) - uPoint[i]; pull[i] = 1. / max(dot(d, d), 1e-5); }
    vec3 c = (uOne * pull.x + uTwo * pull.y + uThree * (pull.z + pull.w)) / dot(pull, vec4(1.));
    color = vec4(pow(c, vec3(.4545)) + grain(vCoord) / 255., 1.);
}
"""

    /** Colours that melt into each other: the plane is bent by finer and finer waves. */
    const val MELT = HOME + """
void main() {
    vec2 p = (2. * vCoord * uSize - uSize) / max(uSize.x, uSize.y);
    for (float n = 1.; n < 20.; n++)
        p += .354 / n * sin(n * p.yx + uTime * vec2(-.49, .5) + n * vec2(.005, .03) + vec2(0., .45)) + vec2(8.75, 12.5);
    vec3 c = uTwo * (1.175 + .05 * sin(3. * p.y));
    c = mix(uThree * 1.1, c, .5 + .5 * sin(3. * p.x));
    c = mix(uOne * 1.1, c, sin(p.x + p.y));
    color = vec4(clamp(c * .9, 0., 1.), 1.);
}
"""

    /** Glowing fog. A few steps through a slowly turning tangle of sheets add up its light. */
    const val FOG = HOME + """
float sheet(vec3 p) {
    float t = uTime * .15;
    p.xz = spin(p.xz, t * .4);
    p.xy = spin(p.xy, t * .3);
    vec3 q = p * 2.2 + t;
    float tangle = dot(sin(q), cos(q.yzx)) * .6;
    return smoothstep(-1.2, 1., length(p) * .9 - 1.6 + tangle);
}
void main() {
    vec3 ray = normalize(vec3((vCoord - .5) * uSize / uSize.y, -1.));
    vec3 glow = vec3(0.);
    float far = 2.3;
    for (int i = 0; i < 6; i++) {
        vec3 p = vec3(0., 0., 5.) + ray * far;
        float open = sheet(p), edge = clamp((open - sheet(p + .1)) * .12, -.1, 1.);
        vec3 light = vec3(.03, .55, .81) + vec3(1., 4.5, 3.) * edge;
        glow = glow * light + smoothstep(1., 0., open) * .7 * light;
        far += min(open, 1.);
    }
    vec3 c = mix(uTwo, mix(uOne, glow, clamp(glow.x, 0., 1.)), clamp(glow.y, 0., 1.));
    color = vec4(c + grain(vCoord) / 255., 1.);
}
"""

    /** Three broad colours that turn and sway around each other. */
    const val FLOW = HOME + """
void main() {
    float t = uTime * 2., tall = uSize.x / uSize.y;
    vec2 p = vCoord - .4;
    float turn = .28 * simplex(vec2(t * .1, p.x * p.y * 1.5));
    p.y /= tall;
    p = spin(p, radians(turn * 590. + 145.));
    p.y *= tall;
    p.x += sin(p.y * 5. + t) / 30.;
    p.y += sin(p.x * 7.5 + t) / 15.;
    vec2 q = spin(p, radians(-5.));
    vec3 low = mix(uThree, uTwo, smoothstep(-.1, .5, q.y));
    vec3 high = mix(low, uOne, smoothstep(-1.1, .5, q.x));
    color = vec4(mix(high, low, smoothstep(-.3, .5, p.y)) + grain(vCoord) / 255., 1.);
}
"""
}
