import { CELL } from "./digits"

/**
 * The refracted light of the app's home page, from ui/light/LightShaders.kt, for the web.
 *
 * `p` is measured in units of `uUnit` pixels with y pointing down, exactly like in the app. There the arrows are
 * flat distance fields; here they are capsules in space, lit by the same formulas, so that they can turn.
 */
const LIGHT = /* glsl */ `
uniform float uUnit;
uniform float uTime;
uniform vec2 uShift;
uniform vec2 uSize;
uniform float uDark;
uniform vec4 uQuiet;
uniform vec4 uTip;
uniform vec2 uSpin;
uniform vec3 uBase;
uniform vec3 uNear;
uniform vec3 uFar;
uniform vec3 uInk;

const float GAP = 0.46;
const vec2 SUN = vec2(0.86, 0.51);
// The middle of the graphic, see AT in stage.ts
const vec2 AT = vec2(0.77, 0.45);

vec2 place() {
  return vec2(gl_FragCoord.x, uSize.y - gl_FragCoord.y) / uUnit + uShift;
}

float seg(vec2 p, vec2 a, vec2 b) {
  vec2 u = p - a;
  vec2 v = b - a;
  return length(u - v * clamp(dot(u, v) / max(dot(v, v), 1e-6), 0.0, 1.0));
}

// Where it is dark, text needs a calm background: the light stays in one part of the picture.
float calm(vec2 p) {
  return smoothstep(uQuiet.x, uQuiet.y, p.x) * (1.0 - smoothstep(uQuiet.z, uQuiet.w, p.y));
}

float front(vec2 p, float r, float g) {
  float y = p.y - uTip.y;
  return p.x - uTip.x + uTip.z * g * (sqrt(y * y + r * r) - r) + uTip.w * y;
}

vec2 pane(float s, float soft) {
  float f = fract(s);
  float cut = 1.0 - smoothstep(1.0 - soft, 1.0, f);
  float rim = smoothstep(max(0.0, 1.0 - soft * 2.2 - 0.02), 1.0 - soft * 0.98, f);
  return vec2(f * f * cut, rim * cut);
}

vec3 scene(vec2 seen) {
  // The sheets move the way the arrows point.
  vec2 p = seen - AT;
  p = vec2(uSpin.x * p.x + uSpin.y * p.y, uSpin.x * p.y - uSpin.y * p.x) + AT;
  float sway = 0.030 * sin(p.y * 3.1 + uTime * 0.23) + 0.022 * sin(p.x * 2.3 - uTime * 0.31 + p.y * 1.7);
  float far = clamp(length((p - uTip.xy) * vec2(0.75, 0.62)), 0.0, 1.0);
  float soft = mix(0.05, 0.62, smoothstep(0.06, 0.62, far));
  float s = (front(p, 0.10, 1.0) + sway) / GAP - uTime * 0.040;
  vec2 a = pane(s, soft);
  vec2 b = pane((front(p, 0.34, 0.76) + sway * 1.8) / (GAP * 1.8043) - uTime * 0.026 - 0.35, min(1.0, soft + 0.30));
  float beam = exp(-2.6 * far * far);
  float lit = (a.x * 0.62 + b.x * 0.55) * (0.35 + 0.65 * beam);
  float rim = a.y * beam;
  vec3 tint = mix(uNear, uFar, clamp(0.5 + 0.9 * (seen.y - uTip.y) - 0.35 * (seen.x - uTip.x) + 0.25 * b.x, 0.0, 1.0));
  if (uDark > 0.5) {
    return uBase + (tint * lit * 0.70 + uInk * rim * 0.15) * mix(0.20, 1.0, calm(seen));
  }
  float f = fract(s);
  float shade = exp(-f * GAP / mix(0.05, 0.16, far)) * smoothstep(0.0, 0.02, f) * beam;
  vec3 col = mix(uBase, tint, clamp(lit * 0.80, 0.0, 1.0));
  col = mix(col, mix(tint, uNear * 0.62, 0.55), shade * 0.22);
  return mix(col, vec3(1.0), rim * 0.80);
}

// A little noise, without which soft gradients show steps.
vec3 grain(vec3 col) {
  vec2 xy = gl_FragCoord.xy;
  float a = fract(sin(dot(xy, vec2(41.37, 289.11))) * 7919.13);
  float b = fract(sin(dot(xy.yx, vec2(73.91, 157.43))) * 6151.77);
  return col + (a + b - 1.0) / 255.0;
}
`

export const QUAD_VERTEX = /* glsl */ `
void main() {
  gl_Position = vec4(position.xy, 1.0, 1.0);
}
`

/** The sheets of light, with the shadow or the glow of the arms, whose ends arrive already projected. */
export const BACK_FRAGMENT = /* glsl */ `
${LIGHT}
uniform vec3 uSurface;
uniform vec2 uFade;
uniform vec4 uArms[4];
uniform vec2 uFacing[4];
uniform float uRadius;
uniform float uShow;
uniform vec3 uTone;

void main() {
  vec2 p = place();
  float down = p.y - uShift.y;
  if (down > uFade.y) {
    gl_FragColor = vec4(uSurface, 1.0);
    return;
  }
  vec3 col = scene(p);
  if (uShow > 0.001) {
    if (uDark > 0.5) {
      for (int i = 0; i < 4; i++) {
        vec2 a = uArms[i].xy;
        vec2 v = uArms[i].zw - a;
        vec2 out_ = p - a - v * clamp(dot(p - a, v) / max(dot(v, v), 1e-6), 0.0, 1.0);
        float d = length(out_) - uRadius;
        if (d < 0.24) {
          float side = max(dot(normalize(out_ + 1e-6), uFacing[i]), 0.0);
          vec3 hue = mix(uNear, uFar, clamp(uTone.x + uTone.y * (p.y - uTone.z), 0.0, 1.0));
          col += hue * exp(-max(d, 0.0) / 0.045) * 0.24 * side * uShow;
        }
      }
    } else {
      vec2 q = p - SUN * 0.040;
      float d = 9.0;
      for (int i = 0; i < 4; i++) d = min(d, seg(q, uArms[i].xy, uArms[i].zw));
      col = mix(col, uNear * 0.62, (1.0 - smoothstep(-0.030, 0.085, d - uRadius)) * 0.24 * uShow);
    }
  }
  col = mix(uSurface, clamp(col, 0.0, 1.0), 1.0 - smoothstep(uFade.x, uFade.y, down));
  gl_FragColor = vec4(grain(col), 1.0);
}
`

/** One arm: two half spheres, of which the one at the end is moved out. The part of the hinge that belongs to the other arm is left out. */
export const ARM_VERTEX = /* glsl */ `
attribute float end;
uniform float uLength;
uniform float uThick;
uniform float uAngle;
varying vec3 vNormal3;
varying float vAcross;

void main() {
  vec3 local = position * uThick;
  local.x += end * uLength;
  float c = cos(uAngle);
  float s = sin(uAngle);
  vec3 bent = vec3(c * local.x - s * local.y, s * local.x + c * local.y, local.z);
  vec3 n = vec3(c * normal.x - s * normal.y, s * normal.x + c * normal.y, normal.z);
  vNormal3 = normalize(normalMatrix * n);
  vAcross = bent.y;
  gl_Position = projectionMatrix * modelViewMatrix * vec4(bent, 1.0);
}
`

export const ARM_FRAGMENT = /* glsl */ `
${LIGHT}
uniform vec3 uTone;
uniform vec2 uFaceArm;
uniform vec2 uFaceTip;
uniform float uSide;
uniform float uRadius;
uniform float uShow;
uniform vec4 uOver[2];
uniform float uIsBehind;
uniform vec3 uGlint;
varying vec3 vNormal3;
varying float vAcross;

void main() {
  if (vAcross * uSide < 0.0) discard;
  vec2 p = place();
  vec3 n3 = normalize(vNormal3);
  // From the middle of the arm, 0, to its outline, 1: what the app gets from its distance field.
  vec2 n = vec2(n3.x, -n3.y);
  float m = clamp(length(n), 0.0, 1.0);
  vec2 facing = normalize(mix(uFaceTip, uFaceArm, abs(vAcross) / (abs(vAcross) + 0.012)));
  float side = dot(n, facing);
  float u = clamp(0.5 + 0.5 * side, 0.0, 1.0);
  float px = 0.9 / uUnit;
  float line = 1.0 - smoothstep(0.7 * px, 2.6 * px, abs((m - 1.0) * uRadius + 1.4 * px));
  vec3 hue = mix(uNear, uFar, clamp(uTone.x + uTone.y * (p.y - uTone.z), 0.0, 1.0));

  // Each colour is bent a little differently, as in a prism.
  vec2 bend = n * m * 0.105;
  vec3 bent = vec3(scene(p - bend * 0.80).r, scene(p - bend).g, scene(p - bend * 1.22).b);

  float gleam = pow(max(dot(n3, normalize(uGlint)), 0.0), 46.0);
  float strip = smoothstep(0.80, 0.93, dot(n3, normalize(vec3(-0.42, 0.62, 0.66)))) * (1.0 - smoothstep(0.93, 0.985, dot(n3, normalize(vec3(-0.42, 0.62, 0.66)))));
  vec3 g;
  if (uDark > 0.5) {
    g = bent * 0.80 + hue * (0.15 + 1.05 * u * u * u);
    g += uInk * line * (0.16 + 0.84 * smoothstep(-0.2, 0.9, side));
    g += uInk * (gleam * 0.55 + strip * 0.045);
  } else {
    g = mix(bent, vec3(1.0), 0.30);
    g = mix(g, hue, 0.16 + 0.80 * smoothstep(0.05, 1.0, u));
    if (uIsBehind > 0.5) {
      vec2 q = p - SUN * 0.040;
      float d = min(seg(q, uOver[0].xy, uOver[0].zw), seg(q, uOver[1].xy, uOver[1].zw)) - uRadius;
      g = mix(g, uNear * 0.62, (1.0 - smoothstep(-0.030, 0.075, d)) * 0.22);
    }
    g = mix(g, vec3(1.0), clamp(line * (0.50 + 0.45 * abs(side)) + gleam * 0.60 + strip * 0.10, 0.0, 1.0));
  }
  gl_FragColor = vec4(grain(clamp(g, 0.0, 1.0)), uShow);
}
`

/** The digits of the version number in refracted light, as the app shows them behind its logo. */
export const DIGITS_FRAGMENT = /* glsl */ `
${LIGHT}
uniform vec3 uSurface;
uniform vec2 uFade;
uniform vec3 uFrom;
uniform vec3 uTo;
uniform float uTurn;
uniform vec3 uPop;
uniform vec2 uTilt;
uniform vec4 uSet;
uniform vec2 uStart;
uniform sampler2D uDigits;

const float STROKE = 0.043;
const vec2 CELL = vec2(${CELL.x.toFixed(2)}, ${CELL.y.toFixed(2)});
const vec2 GRID = vec2(${CELL.width.toFixed(1)}, ${CELL.height.toFixed(1)});

// Distance to the middle of the stroke, from the drawings in digits.ts. A digit is one unit tall.
float digit(vec2 p, float n) {
  vec2 inside = clamp(p, -CELL + CELL / GRID, CELL - CELL / GRID);
  vec2 at = (inside / CELL + 1.0) * 0.5;
  return texture2D(uDigits, vec2((n + at.x) / 10.0, at.y)).r + length(p - inside);
}

float digitAt(vec2 p, float x, float grow, float depth, float from, float to) {
  if (grow < 0.02) return 9.0;
  vec2 home = vec2(uSet.x + x * uSet.z, uSet.y) + uTilt * depth;
  vec2 c = mix(uStart, home, clamp(grow, 0.0, 1.0));
  float s = uSet.z * grow;
  vec2 q = (p - c) / s / uSet.w;
  float d = digit(q, from);
  if (from != to) d = mix(d, digit(q, to), uTurn) - 0.10 * sin(3.14159 * uTurn);
  return (d * uSet.w - STROKE) * s;
}

float dotAt(vec2 p, float x, float grow, float depth) {
  if (grow < 0.02) return 9.0;
  vec2 home = vec2(uSet.x + x * uSet.z, uSet.y + (0.5 * uSet.w - 0.010) * uSet.z) + uTilt * depth;
  return length(p - mix(uStart, home, clamp(grow, 0.0, 1.0))) - 0.053 * uSet.z * grow;
}

float part(vec2 p, float i) {
  if (i < 0.5) return digitAt(p, -0.410, uPop.x, 0.4, uFrom.x, uTo.x);
  if (i < 1.5) return digitAt(p, -0.064, uPop.y, 0.7, uFrom.y, uTo.y);
  if (i < 2.5) return digitAt(p, 0.334, uPop.z, 1.0, uFrom.z, uTo.z);
  if (i < 3.5) return dotAt(p, -0.270, uPop.y, 0.55);
  return dotAt(p, 0.133, uPop.z, 0.85);
}

float across(vec2 p) { return (p.x - uSet.x) * 0.86 + (p.y - uSet.y) * 0.51; }

vec3 sheet(vec3 col, vec2 p, float i) {
  bool dark = uDark > 0.5;
  float d = part(p, i);
  if (d > (dark ? 0.24 : 0.12)) return col;
  float e = 0.003;
  vec2 n = normalize(vec2(part(p + vec2(e, 0.0), i) - d, part(p + vec2(0.0, e), i) - d) + 1e-6);
  float px = 0.9 / uUnit;
  float side = dot(n, SUN);
  float inside = 1.0 - smoothstep(-px, px, d);
  vec3 hue = mix(uNear, uFar, clamp(0.5 + 0.9 * (p.y - uSet.y) / uSet.z, 0.0, 1.0));
  if (dark) {
    col += hue * exp(-max(d, 0.0) / 0.045) * 0.30 * max(side, 0.0) * (1.0 - inside);
  } else {
    float shadow = 1.0 - smoothstep(-0.030, 0.075, part(p - SUN * 0.040, i));
    col = mix(col, uNear * 0.62, shadow * 0.20 * (1.0 - inside));
  }
  if (inside <= 0.0) return col;
  float w = 0.62 * (i < 2.5 ? STROKE : 0.053) * uSet.z;
  float m = clamp((d + w) / w, 0.0, 1.0);
  float lean = 0.10 + 0.34 * across(p) + 0.10 * (p.y - uSet.y) / uSet.z;
  float u = clamp(0.5 + 0.5 * side * m + lean, 0.0, 1.0);
  float line = 1.0 - smoothstep(0.7 * px, 2.4 * px, abs(d + 1.4 * px));
  vec3 bent = scene(p - n * m * m * 0.030);
  float band = (across(p) - fract(uTime * 0.055) * 3.4 + 1.0) / 0.060;
  vec3 g;
  if (dark) {
    g = mix(bent, col, 0.5) * 0.75 + hue * (0.15 + 1.05 * u * u * u);
    g += uInk * line * (0.16 + 0.84 * smoothstep(-0.2, 0.9, side));
  } else {
    g = mix(mix(bent, col, 0.5), vec3(1.0), 0.30);
    g = mix(g, hue, 0.16 + 0.80 * smoothstep(0.05, 1.0, u));
    g = mix(g, vec3(1.0), line * (0.50 + 0.45 * abs(side)));
  }
  g = mix(g, vec3(1.0), exp(-band * band) * (dark ? 0.10 : 0.34));
  return mix(col, g, inside);
}

void main() {
  vec2 p = place();
  float down = p.y - uShift.y;
  if (down > uFade.y) {
    gl_FragColor = vec4(uSurface, 1.0);
    return;
  }
  vec3 col = scene(p);
  if (uPop.x > 0.02 || uPop.y > 0.02 || uPop.z > 0.02) {
    col = sheet(col, p, 2.0);
    col = sheet(col, p, 4.0);
    col = sheet(col, p, 1.0);
    col = sheet(col, p, 3.0);
    col = sheet(col, p, 0.0);
  }
  col = mix(uSurface, clamp(col, 0.0, 1.0), 1.0 - smoothstep(uFade.x, uFade.y, down));
  gl_FragColor = vec4(grain(col), 1.0);
}
`
