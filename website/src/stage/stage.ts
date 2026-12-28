import {
  BufferAttribute,
  CapsuleGeometry,
  Color,
  Group,
  Mesh,
  PerspectiveCamera,
  PlaneGeometry,
  Scene,
  ShaderMaterial,
  Vector2,
  Vector3,
  Vector4,
  WebGLRenderer,
} from "three"
import type { IUniform } from "three"
import { digitAtlas } from "./digits"
import { MARKS, THICKNESS } from "./marks"
import type { Arm, Mark } from "./marks"
import { regions } from "./regions"
import type { Pose, Region, StageInput } from "./regions"
import {
  ARM_FRAGMENT,
  ARM_VERTEX,
  BACK_FRAGMENT,
  DIGITS_FRAGMENT,
  QUAD_VERTEX,
} from "./shaders"

/** Where the graphic is in the coordinates of the shaders, and its size there: as on the home page of the app. */
const AT = new Vector2(0.77, 0.45)
const SCALE = 0.93
const CAMERA = 3.4

type Palette = { base: string; near: string; far: string; ink: string }
// ui/light/LightLook.kt, for a whole page
const COLORS: Record<Mark, { light: Palette; dark: Palette; speed: number }> = {
  go: {
    light: { base: "#eff5f7", near: "#1f86ae", far: "#3db39c", ink: "#ffffff" },
    dark: { base: "#03090c", near: "#0f86ba", far: "#1fae8c", ink: "#bff6ff" },
    speed: 1,
  },
  paused: {
    light: { base: "#f0f3f5", near: "#717c8f", far: "#98a2b3", ink: "#ffffff" },
    dark: { base: "#05090b", near: "#5c6678", far: "#7f8aa0", ink: "#e6ecf8" },
    speed: 0,
  },
  off: {
    light: { base: "#f6f2f3", near: "#d0393f", far: "#e8737a", ink: "#ffffff" },
    dark: { base: "#0a0608", near: "#c22b33", far: "#d9525f", ink: "#ffd3d3" },
    speed: 0.25,
  },
  warn: {
    light: { base: "#f6f5f0", near: "#df7a12", far: "#f0a43c", ink: "#ffffff" },
    dark: { base: "#090805", near: "#c46a0c", far: "#e39a2e", ink: "#ffe9c2" },
    speed: 0.6,
  },
}
const SURFACE = { light: "#eff5f7", dark: "#03090c" }

/** Colours stay as they are written: the shaders of the app mix them without converting. */
const raw = (hex: string) => {
  const n = parseInt(hex.slice(1), 16)
  return new Color((n >> 16) / 255, ((n >> 8) & 255) / 255, (n & 255) / 255)
}
const lerp = (a: number, b: number, t: number) => a + (b - a) * t
const settle = (t: number) => 1 - (1 - t) ** 3
/** Goes a little too far and comes back, like a hinge that snaps in. */
const snap = (t: number) => 1 + 2.1 * (t - 1) ** 3 + 1.1 * (t - 1) ** 2
const digits = (version: string) =>
  new Vector3(...(version.split(".").map(Number) as [number, number, number]))

export class LightStage {
  private readonly renderer: WebGLRenderer
  private readonly scene = new Scene()
  private readonly camera = new PerspectiveCamera(30, 1, 0.1, 20)
  private readonly group = new Group()
  private readonly back: Mesh<PlaneGeometry, ShaderMaterial>
  private readonly number: Mesh<PlaneGeometry, ShaderMaterial>
  private readonly arms: Mesh<CapsuleGeometry, ShaderMaterial>[]

  private readonly shared = {
    uUnit: { value: 1 },
    uTime: { value: 6 },
    uShift: { value: new Vector2() },
    uSize: { value: new Vector2() },
    uDark: { value: 0 },
    uQuiet: { value: new Vector4(-2, -1, 9, 10) },
    uTip: { value: new Vector4(AT.x + 0.09, AT.y + 0.01, 0.92, 0) },
    uSpin: { value: new Vector2(1, 0) },
    uBase: { value: raw(COLORS.paused.light.base) },
    uNear: { value: raw(COLORS.paused.light.near) },
    uFar: { value: raw(COLORS.paused.light.far) },
    uInk: { value: raw(COLORS.paused.light.ink) },
    uSurface: { value: raw(SURFACE.light) },
    uFade: { value: new Vector2(8, 9) },
    uTone: { value: new Vector3(0.45, 1.1 / SCALE, AT.y) },
    uRadius: { value: THICKNESS * SCALE },
    uShow: { value: 0 },
    uGlint: { value: new Vector3(-0.3, 0.55, 0.78) },
  } satisfies Record<string, IUniform>
  private readonly armUniform = {
    value: Array.from({ length: 4 }, () => new Vector4()),
  }
  private readonly facingUniform = {
    value: Array.from({ length: 4 }, () => new Vector2(1, 0)),
  }

  private readonly atlas = digitAtlas()

  private input: StageInput
  private region: Region | null = null
  private mark: Mark = "paused"
  private pose: Pose | null = null
  private from: Pose | null = null
  private poseMix = 1
  private armsFrom: Arm[] = MARKS.paused
  private armsNow: Arm[] = MARKS.paused
  private armMix = 1
  private speed = 0
  private colorMix = 1
  private readonly colorFrom = ["uBase", "uNear", "uFar", "uInk"].map(
    () => new Color()
  )
  private readonly pop = [0, 0, 0]
  private readonly popSpeed = [0, 0, 0]
  private turn = 1

  private readonly pointer = new Vector2()
  private readonly lean = new Vector2()
  private touched = -1e9
  private frame = 0
  private last = 0
  private drawn = 0
  private ratio: number
  private slow = 0
  private lost = false
  private gone = false
  private ready = false
  private digitsAsked = false
  private digitsReady = false
  private readonly spot = new Vector3()
  onVisible?: (visible: boolean) => void
  private wasVisible: boolean | null = null

  constructor(
    private readonly canvas: HTMLCanvasElement,
    input: StageInput,
    onReady: () => void
  ) {
    this.input = input
    this.renderer = new WebGLRenderer({
      canvas,
      antialias: true,
      alpha: false,
      powerPreference: "low-power",
      stencil: false,
    })
    const isPhone = matchMedia("(pointer: coarse)").matches
    this.ratio = Math.min(devicePixelRatio, isPhone ? 1.75 : 1.5)

    const plane = new PlaneGeometry(2, 2)
    const quad = (
      fragmentShader: string,
      uniforms: Record<string, IUniform>
    ) => {
      const mesh = new Mesh(
        plane,
        new ShaderMaterial({
          vertexShader: QUAD_VERTEX,
          fragmentShader,
          uniforms: { ...this.shared, ...uniforms },
          depthWrite: false,
          depthTest: false,
        })
      )
      mesh.frustumCulled = false
      mesh.renderOrder = -1
      return mesh
    }
    this.back = quad(BACK_FRAGMENT, {
      uArms: this.armUniform,
      uFacing: this.facingUniform,
    })
    this.number = quad(DIGITS_FRAGMENT, {
      uFrom: { value: new Vector3(1, 0, 0) },
      uTo: { value: new Vector3(1, 0, 0) },
      uTurn: { value: 1 },
      uPop: { value: new Vector3() },
      uTilt: { value: new Vector2() },
      uSet: { value: new Vector4(AT.x, AT.y, 0.925, 0.43) },
      uStart: { value: new Vector2(AT.x, AT.y) },
      uDigits: { value: this.atlas },
    })
    this.scene.add(this.back)

    // A capsule whose two ends lie on top of each other; the shader pulls them apart.
    const capsule = new CapsuleGeometry(1, 1, 18, 56)
    capsule.rotateZ(-Math.PI / 2)
    const position = capsule.getAttribute("position")
    const end = new Float32Array(position.count)
    for (let i = 0; i < position.count; i++) {
      const x = position.getX(i)
      end[i] = x > 0 ? 1 : 0
      position.setX(i, x - Math.sign(x) * 0.5)
    }
    capsule.setAttribute("end", new BufferAttribute(end, 1))
    this.arms = [0, 1, 2, 3].map((i) => {
      const mesh = new Mesh(
        capsule,
        new ShaderMaterial({
          vertexShader: ARM_VERTEX,
          fragmentShader: ARM_FRAGMENT,
          transparent: true,
          uniforms: {
            ...this.shared,
            uLength: { value: 0.1 },
            uThick: { value: THICKNESS },
            uAngle: { value: 0 },
            uFaceArm: { value: new Vector2(1, 0) },
            uFaceTip: { value: new Vector2(1, 0) },
            uSide: { value: i % 2 ? -1 : 1 },
            uIsBehind: { value: i < 2 ? 1 : 0 },
            uOver: { value: this.armUniform.value.slice(2) },
          },
        })
      )
      mesh.frustumCulled = false
      // The one in front first, so that nothing is mixed with what it covers.
      mesh.renderOrder = i < 2 ? 1 : 0
      this.group.add(mesh)
      return mesh
    })
    this.scene.add(this.group)

    canvas.addEventListener("webglcontextlost", this.onLost)
    canvas.addEventListener("webglcontextrestored", this.onRestored)
    addEventListener("pointermove", this.onPointer, { passive: true })
    addEventListener("deviceorientation", this.onTilt, { passive: true })
    addEventListener("resize", this.resize)
    document.addEventListener("visibilitychange", this.onPage)
    this.resize()
    this.applyTheme()
    // Compiled beside the page where the browser can, so that scrolling does not wait for the graphics driver.
    void this.renderer.compileAsync(this.scene, this.camera).then(() => {
      if (this.gone) return
      this.ready = true
      this.frame = requestAnimationFrame(this.tick)
      onReady()
    })
  }

  set(input: StageInput) {
    const wasDark = this.input.dark
    this.input = input
    if (wasDark !== input.dark) this.applyTheme()
    this.drawn = 0
  }

  dispose() {
    this.gone = true
    cancelAnimationFrame(this.frame)
    this.canvas.removeEventListener("webglcontextlost", this.onLost)
    this.canvas.removeEventListener("webglcontextrestored", this.onRestored)
    removeEventListener("pointermove", this.onPointer)
    removeEventListener("deviceorientation", this.onTilt)
    removeEventListener("resize", this.resize)
    document.removeEventListener("visibilitychange", this.onPage)
    for (const mesh of [this.back, this.number, ...this.arms]) {
      mesh.geometry.dispose()
      mesh.material.dispose()
    }
    this.atlas.dispose()
    this.renderer.dispose()
  }

  private readonly onLost = (event: Event) => {
    event.preventDefault()
    this.lost = true
  }
  private readonly onRestored = () => {
    this.lost = false
  }
  private readonly onPage = () => {
    cancelAnimationFrame(this.frame)
    if (!document.hidden && this.ready) {
      this.last = 0
      this.frame = requestAnimationFrame(this.tick)
    }
  }
  private readonly onPointer = (event: PointerEvent) => {
    if (event.pointerType !== "mouse" && event.pointerType !== "pen") return
    this.pointer.set(
      (event.clientX / innerWidth) * 2 - 1,
      (event.clientY / innerHeight) * 2 - 1
    )
    this.touched = performance.now()
  }
  /** Phones that allow it without asking let the glass follow the hand. */
  private readonly onTilt = (event: DeviceOrientationEvent) => {
    if (event.gamma === null || event.beta === null) return
    const clamp = (n: number) => Math.max(-1, Math.min(1, n))
    this.pointer.set(clamp(event.gamma / 32), clamp((event.beta - 48) / 32))
  }

  private readonly resize = () => {
    const { clientWidth: width, clientHeight: height } = this.canvas
    if (!width || !height) return
    this.renderer.setPixelRatio(this.ratio)
    this.renderer.setSize(width, height, false)
    this.camera.aspect = width / height
    this.drawn = 0
  }

  private palette() {
    return COLORS[this.mark][this.input.dark ? "dark" : "light"]
  }

  private applyTheme() {
    this.shared.uDark.value = this.input.dark ? 1 : 0
    this.shared.uSurface.value.copy(
      raw(this.input.dark ? SURFACE.dark : SURFACE.light)
    )
    // The colours of day and night have too little in common to blend.
    this.colorMix = 1
    this.paint(1)
  }

  private paint(mix: number) {
    const { uBase, uNear, uFar, uInk } = this.shared
    const palette = this.palette()
    const goal = [palette.base, palette.near, palette.far, palette.ink]
    ;[uBase, uNear, uFar, uInk].forEach((uniform, i) =>
      uniform.value.lerpColors(this.colorFrom[i], raw(goal[i]), mix)
    )
  }

  private setMark(mark: Mark, animate: boolean) {
    if (mark === this.mark) return
    const { uBase, uNear, uFar, uInk } = this.shared
    ;[uBase, uNear, uFar, uInk].forEach((uniform, i) =>
      this.colorFrom[i].copy(uniform.value)
    )
    this.armsFrom = this.armsNow
    this.mark = mark
    this.armMix = this.colorMix = animate ? 0 : 1
    if (!animate) {
      this.armsNow = MARKS[mark]
      this.paint(1)
    }
  }

  private mirrored = false
  private mirror(mirrored: boolean) {
    if (mirrored === this.mirrored) return
    this.mirrored = mirrored
    this.canvas.style.transform = mirrored ? "scaleX(-1)" : ""
  }

  /** The region that shows most of itself. */
  private find(): { region: Region; rect: DOMRect } | null {
    let best: { region: Region; rect: DOMRect } | null = null
    let most = 0
    for (const region of regions) {
      const rect = region.element.getBoundingClientRect()
      const seen = Math.min(rect.bottom, innerHeight) - Math.max(rect.top, 0)
      if (seen > most) {
        most = seen
        best = { region, rect }
      }
    }
    return best
  }

  private readonly tick = (now: number) => {
    this.frame = requestAnimationFrame(this.tick)
    const found = this.lost ? null : this.find()
    const visible = found !== null
    if (visible !== this.wasVisible) {
      this.wasVisible = visible
      this.canvas.style.visibility = visible ? "visible" : "hidden"
      this.onVisible?.(visible)
    }
    if (!found) {
      this.region = null
      this.last = 0
      return
    }

    const { still } = this.input
    const { region, rect } = found
    const goal = region.pose(rect.width, rect.height)
    if (region !== this.region) {
      // Coming from another place of the light it moves over; after a pause it is just there.
      this.from = this.region || (this.pose && this.last) ? this.pose : null
      this.poseMix = this.from && !still ? 0 : 1
      this.region = region
    }
    this.mirror(this.input.rtl && !goal.version)
    const mark = region.fixed || this.input.active ? goal.mark : "paused"
    this.setMark(mark, !still)

    const moves =
      this.armMix < 1 ||
      this.poseMix < 1 ||
      this.colorMix < 1 ||
      this.turn < 1 ||
      this.pop.some((one) => Math.abs(one - (goal.version ? 1 : 0)) > 0.004) ||
      this.lean.distanceTo(this.pointer) > 0.004
    const busy = moves || now - this.touched < 400
    // Slow light looks the same with fewer frames and is easier on the battery.
    if (!busy && this.last && now - this.last < 30 && this.top === rect.top)
      return
    if (
      still &&
      !moves &&
      this.drawn > 2 &&
      this.top === rect.top &&
      !goal.version
    )
      return
    const seconds = this.last ? Math.min((now - this.last) / 1000, 0.05) : 0.016
    if (busy) this.watch(now)
    this.last = now
    this.top = rect.top
    this.advance(seconds, goal, still)
    this.place(goal, rect)
    this.renderer.render(this.scene, this.camera)
    this.drawn++
  }
  private top = 0

  /** Takes fewer pixels when a phone cannot keep up. */
  private watch(now: number) {
    if (!this.last || now - this.last > 200) return
    this.slow = this.slow * 0.94 + (now - this.last) * 0.06
    if (this.slow > 24 && this.ratio > 0.8 && this.drawn > 40) {
      this.ratio = Math.max(0.75, this.ratio * 0.8)
      this.slow = 0
      this.resize()
    }
  }

  /** Only one page shows digits, so the others do not wait for their shader. */
  private loadDigits() {
    if (this.digitsAsked) return
    this.digitsAsked = true
    void this.renderer
      .compileAsync(this.number, this.camera, this.scene)
      .then(() => {
        this.digitsReady = true
        this.scene.add(this.number)
      })
  }

  private advance(seconds: number, goal: Pose, still: boolean) {
    const { speed } = COLORS[this.mark]
    this.speed += ((still ? 0 : speed) - this.speed) * Math.min(1, seconds * 3)
    this.shared.uTime.value += seconds * this.speed

    if (this.armMix < 1) {
      this.armMix = Math.min(1, this.armMix + seconds / 0.85)
      const t = snap(this.armMix)
      this.armsNow = MARKS[this.mark].map((to, i) => {
        const from = this.armsFrom[i]
        return {
          x: lerp(from.x, to.x, t),
          y: lerp(from.y, to.y, t),
          angle: lerp(from.angle, to.angle, t),
          length: Math.max(0, lerp(from.length, to.length, t)),
        }
      })
    }
    if (this.colorMix < 1) {
      this.colorMix = Math.min(1, this.colorMix + seconds / 0.9)
      this.paint(settle(this.colorMix))
    }
    if (this.poseMix < 1)
      this.poseMix = Math.min(1, this.poseMix + seconds / 1.15)

    const follow = Math.min(1, seconds * (still ? 60 : 4.5))
    if (!still) this.lean.lerp(this.pointer, follow)

    const digit = this.number.material.uniforms
    if (goal.version) {
      const wanted = digits(goal.version)
      if (this.turn < 1) this.turn = Math.min(1, this.turn + seconds / 0.5)
      else if (!wanted.equals(digit.uTo.value)) {
        digit.uFrom.value.copy(digit.uTo.value)
        digit.uTo.value.copy(wanted)
        this.turn = this.pop[0] > 0.1 && !still ? 0 : 1
        if (this.turn === 1) digit.uFrom.value.copy(wanted)
      }
      digit.uTurn.value = settle(this.turn)
    }
    if (goal.version) this.loadDigits()
    const isOut = goal.version !== undefined && this.digitsReady
    for (let i = 0; i < 3; i++) {
      const to = isOut && (i === 0 || this.pop[i - 1] > 0.3) ? 1 : 0
      if (still) {
        this.pop[i] = isOut ? 1 : 0
        continue
      }
      this.popSpeed[i] +=
        ((to - this.pop[i]) * (to ? 120 : 220) -
          this.popSpeed[i] * (to ? 14 : 28)) *
        Math.min(seconds, 0.034)
      this.pop[i] = Math.max(
        0,
        this.pop[i] + this.popSpeed[i] * Math.min(seconds, 0.034)
      )
    }
    digit.uPop.value.set(...(this.pop as [number, number, number]))
    digit.uTilt.value.set(this.lean.x * 0.022, this.lean.y * 0.016)
    const showsNumber = isOut || this.pop[0] > 0.02
    this.number.visible = showsNumber
    this.back.visible = !showsNumber
  }

  private place(goal: Pose, rect: DOMRect) {
    const { clientWidth: width, clientHeight: height } = this.canvas
    const s = this.shared
    let pose = goal
    if (this.poseMix < 1 && this.from) {
      const t = settle(this.poseMix)
      const { from } = this
      const pair = <T extends number[]>(a: T, b: T) =>
        a.map((n, i) => lerp(n, b[i], t)) as T
      pose = {
        ...goal,
        x: lerp(from.x, goal.x, t),
        y: lerp(from.y, goal.y, t),
        unit: lerp(from.unit, goal.unit, t),
        roll: lerp(from.roll, goal.roll, t),
        show: lerp(from.show, goal.show, t),
        fade: pair(from.fade, goal.fade),
        quiet: pair(from.quiet, goal.quiet),
      }
    } else {
      this.pose = goal
    }
    if (this.poseMix >= 1) this.from = null

    const { unit } = pose
    const lean = this.mirrored ? -this.lean.x : this.lean.x
    // The graphic stays behind a little when the page is scrolled.
    const top = rect.top * 0.72
    // Turned around afterwards, so it is measured from the other side.
    const edge = this.mirrored ? width - rect.right : rect.left
    const x = pose.x * rect.width + edge
    const y = pose.y * rect.height + top
    const pixels = this.ratio
    s.uUnit.value = unit * pixels
    s.uSize.value.set(width * pixels, height * pixels)
    s.uShift.value.set(AT.x - x / unit, AT.y - y / unit)
    s.uFade.value.set(
      (pose.fade[0] * rect.height + rect.top) / unit,
      (pose.fade[1] * rect.height + rect.top) / unit
    )
    const [left, right, above, below] = pose.quiet
    s.uQuiet.value.set(AT.x + left, AT.x + right, AT.y + above, AT.y + below)
    const roll = (pose.roll * Math.PI) / 180
    s.uSpin.value.set(Math.cos(roll), Math.sin(roll))
    s.uShow.value = pose.show
    s.uGlint.value.set(-0.25 + lean * 0.7, 0.5 - this.lean.y * 0.6, 0.8)
    s.uTip.value.x = AT.x + (goal.version ? 0.4 : 0.09)

    this.camera.fov =
      (2 * Math.atan(height / unit / 2 / CAMERA) * 180) / Math.PI
    this.camera.position.set(0, 0, CAMERA)
    this.camera.updateProjectionMatrix()

    const { group } = this
    const idle = s.uTime.value
    const away = Math.min(1, Math.max(0, -rect.top / Math.max(rect.height, 1)))
    group.visible = pose.show > 0.01
    group.position.set((x - width / 2) / unit, (height / 2 - y) / unit, 0)
    group.rotation.set(
      0.1 + this.lean.y * 0.3 + Math.sin(idle * 0.42) * 0.045,
      -0.3 + lean * 0.42 + Math.sin(idle * 0.31 + 1) * 0.07 - away * 0.8,
      -roll,
      "ZXY"
    )
    group.scale.setScalar(SCALE * (0.72 + 0.28 * pose.show))
    group.updateMatrixWorld(true)
    this.camera.updateMatrixWorld()

    this.arms.forEach((mesh, i) => {
      const arm = this.armsNow[i]
      const other = this.armsNow[i ^ 1]
      const { uniforms } = mesh.material
      const z = i < 2 ? -0.03 : 0.03
      const angle = (arm.angle * Math.PI) / 180
      mesh.position.set(arm.x, -arm.y, z)
      uniforms.uLength.value = arm.length
      uniforms.uAngle.value = -angle
      const side = i % 2 ? -1 : 1
      const facing = (degrees: number, sign: number) => {
        const a = (degrees * Math.PI) / 180
        return [-Math.sin(a) * sign, Math.cos(a) * sign] as const
      }
      const own = facing(arm.angle, side)
      const pair = facing(other.angle, -side)
      this.turned(own[0], own[1], uniforms.uFaceArm.value)
      this.turned(own[0] + pair[0], own[1] + pair[1], uniforms.uFaceTip.value)
      this.facingUniform.value[i].copy(uniforms.uFaceArm.value)
      const line = this.armUniform.value[i]
      this.seen(arm.x, -arm.y, z, width, height, unit)
      line.x = this.spot.x
      line.y = this.spot.y
      this.seen(
        arm.x + Math.cos(angle) * arm.length,
        -(arm.y + Math.sin(angle) * arm.length),
        z,
        width,
        height,
        unit
      )
      line.z = this.spot.x
      line.w = this.spot.y
    })
  }

  /** A direction of the graphic as it looks on the screen, with y pointing down. */
  private turned(x: number, y: number, out: Vector2) {
    this.spot.set(x, -y, 0).applyQuaternion(this.group.quaternion)
    out.set(this.spot.x, -this.spot.y).normalize()
  }

  /** A point of the graphic in the coordinates of the shaders. */
  private seen(
    x: number,
    y: number,
    z: number,
    width: number,
    height: number,
    unit: number
  ) {
    this.spot
      .set(x, y, z)
      .applyMatrix4(this.group.matrixWorld)
      .project(this.camera)
    this.spot.set(
      (((this.spot.x + 1) / 2) * width) / unit + this.shared.uShift.value.x,
      (((1 - this.spot.y) / 2) * height) / unit + this.shared.uShift.value.y,
      0
    )
  }
}
