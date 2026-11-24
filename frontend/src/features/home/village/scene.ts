import * as THREE from 'three'
import { RoundedBoxGeometry } from 'three/examples/jsm/geometries/RoundedBoxGeometry.js'

export interface VillageOptions {
  /** 0 = 구름 위, 1~5 = 분야별 건물, 6 = 마을 위로 빠져나감. 소수는 두 지점 사이 */
  getStop: () => number
  lowPower: boolean
  reducedMotion: boolean
}

export interface Village {
  setActive(active: boolean): void
  dispose(): void
}

export const STOP_COUNT = 7
const STATION_GAP = 42
const LANDMARK_X = 7
const GATE_Z = -STATION_GAP * 4 - 46

const COLOR = {
  white: '#ffffff',
  tile: '#f4f7fc',
  blue: '#2f6bff',
  navy: '#1d3a8a',
  sky: '#9ec2ff',
  lime: '#b6f06a',
  pass: '#ffd23f',
  grass: '#c4e6ad',
  hill: '#dfece4',
  trunk: '#9a7550',
  leaf: '#62c37a',
  coral: '#ff7a59',
  mint: '#5fd3a8',
  pink: '#ff8fab',
  lavender: '#9b7bff',
  briefcase: '#e7a53c',
}

// 같은 색 재질은 하나만 만든다
const materials = new Map<string, THREE.MeshStandardMaterial>()
function mat(color: string) {
  let m = materials.get(color)
  if (!m) {
    m = new THREE.MeshStandardMaterial({ color, roughness: 0.55, metalness: 0 })
    materials.set(color, m)
  }
  return m
}

function rbox(w: number, h: number, d: number, color: string, radius = Math.min(w, h, d) * 0.18) {
  const mesh = new THREE.Mesh(new RoundedBoxGeometry(w, h, d, 3, radius), mat(color))
  mesh.castShadow = true
  mesh.receiveShadow = true
  return mesh
}

function at<T extends THREE.Object3D>(obj: T, x: number, y: number, z: number): T {
  obj.position.set(x, y, z)
  return obj
}

function tileTexture() {
  const size = 128
  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = size
  const ctx = canvas.getContext('2d')!
  ctx.fillStyle = COLOR.tile
  ctx.fillRect(0, 0, size, size)
  ctx.strokeStyle = '#cfdcf3'
  ctx.lineWidth = 6
  ctx.strokeRect(0, 0, size, size)
  const texture = new THREE.CanvasTexture(canvas)
  texture.wrapS = texture.wrapT = THREE.RepeatWrapping
  texture.colorSpace = THREE.SRGBColorSpace
  return texture
}

// 시드 고정 난수: 새로고침해도 마을 배치가 같다
function random(seed: number) {
  return () => {
    seed = (seed * 16807) % 2147483647
    return (seed - 1) / 2147483646
  }
}

interface Floater {
  obj: THREE.Object3D
  baseY: number
  amp: number
  speed: number
  spin: number
  phase: number
}

function cloud(rand: () => number, scale: number) {
  const group = new THREE.Group()
  const puffs = 3 + Math.floor(rand() * 3)
  for (let i = 0; i < puffs; i++) {
    const w = (2.5 + rand() * 3) * scale
    const h = (1.2 + rand() * 1.2) * scale
    const puff = rbox(w, h, w * 0.8, COLOR.white, h * 0.45)
    puff.castShadow = false
    group.add(at(puff, (i - puffs / 2) * 1.8 * scale, rand() * 0.8 * scale, (rand() - 0.5) * 2 * scale))
  }
  return group
}

function tree(rand: () => number) {
  const group = new THREE.Group()
  const height = 1.6 + rand() * 1.4
  const trunk = new THREE.Mesh(new THREE.CylinderGeometry(0.16, 0.2, height * 0.5, 6), mat(COLOR.trunk))
  trunk.castShadow = true
  group.add(at(trunk, 0, height * 0.25, 0))
  const leaf = new THREE.Mesh(new THREE.ConeGeometry(0.9 + rand() * 0.4, height, 6), mat(COLOR.leaf))
  leaf.castShadow = true
  group.add(at(leaf, 0, height * 0.5 + height * 0.45, 0))
  return group
}

function house(body: string, roof: string, scale = 1) {
  const group = new THREE.Group()
  group.add(at(rbox(3.2 * scale, 2.4 * scale, 3 * scale, body), 0, 1.2 * scale, 0))
  const top = new THREE.Mesh(new THREE.ConeGeometry(2.6 * scale, 1.7 * scale, 4), mat(roof))
  top.rotation.y = Math.PI / 4
  top.castShadow = true
  group.add(at(top, 0, 2.4 * scale + 0.85 * scale, 0))
  group.add(at(rbox(0.8 * scale, 1.3 * scale, 0.1, COLOR.navy, 0.04), 0.5 * scale, 0.65 * scale, 1.5 * scale))
  group.add(at(rbox(0.8 * scale, 0.7 * scale, 0.1, COLOR.sky, 0.04), -0.8 * scale, 1.4 * scale, 1.5 * scale))
  return group
}

// 분야별 상징 건물. floaters에는 둥둥 떠다닐 물체를 넣는다
function jobLandmark(floaters: Floater[]) {
  const group = new THREE.Group()
  const tower = new THREE.Group()
  tower.add(at(rbox(3, 7, 3, COLOR.white), 0, 3.5, 0))
  for (let row = 0; row < 5; row++) {
    tower.add(at(rbox(2.2, 0.45, 0.12, COLOR.blue, 0.05), 0, 1.4 + row * 1.15, 1.52))
  }
  group.add(at(tower, -0.6, 0, -0.8))
  const side = new THREE.Group()
  side.add(at(rbox(2.4, 4.4, 2.4, COLOR.sky), 0, 2.2, 0))
  for (let row = 0; row < 3; row++) side.add(at(rbox(1.6, 0.4, 0.12, COLOR.white, 0.05), 0, 1.2 + row * 1.05, 1.22))
  group.add(at(side, 2.4, 0, 0.8))
  const briefcase = new THREE.Group()
  briefcase.add(rbox(1.8, 1.25, 0.6, COLOR.briefcase, 0.14))
  const handle = new THREE.Mesh(new THREE.TorusGeometry(0.32, 0.08, 8, 16, Math.PI), mat(COLOR.navy))
  briefcase.add(at(handle, 0, 0.62, 0))
  briefcase.add(at(rbox(1.82, 0.12, 0.62, COLOR.navy, 0.04), 0, 0.1, 0))
  group.add(at(briefcase, -0.6, 9, -0.8))
  floaters.push({ obj: briefcase, baseY: 9, amp: 0.35, speed: 1.2, spin: 0.5, phase: 0 })
  return group
}

function housingLandmark(floaters: Floater[]) {
  const group = new THREE.Group()
  group.add(at(house(COLOR.white, COLOR.coral, 1.15), 0, 0, 0))
  group.add(at(house(COLOR.white, COLOR.mint, 0.75), 3.6, 0, 1.2))
  group.add(at(house(COLOR.sky, COLOR.coral, 0.65), -3.2, 0, 1.6))
  const key = new THREE.Group()
  const ring = new THREE.Mesh(new THREE.TorusGeometry(0.45, 0.14, 10, 20), mat(COLOR.pass))
  key.add(ring)
  key.add(at(rbox(1.4, 0.24, 0.24, COLOR.pass, 0.08), 0.95, 0, 0))
  key.add(at(rbox(0.22, 0.4, 0.24, COLOR.pass, 0.06), 1.45, -0.24, 0))
  group.add(at(key, 0, 7.2, 0))
  floaters.push({ obj: key, baseY: 7.2, amp: 0.3, speed: 1.1, spin: 0.7, phase: 1 })
  return group
}

function educationLandmark(floaters: Floater[]) {
  const group = new THREE.Group()
  group.add(at(rbox(6.4, 3, 2.8, COLOR.white), 0, 1.5, 0))
  for (let i = -2; i <= 2; i++) if (i !== 0) group.add(at(rbox(0.8, 0.9, 0.12, COLOR.sky, 0.05), i * 1.3, 1.7, 1.42))
  group.add(at(rbox(1.9, 5.4, 2, COLOR.white), 0, 2.7, 0.3))
  const roof = new THREE.Mesh(new THREE.ConeGeometry(1.6, 1.6, 4), mat(COLOR.blue))
  roof.rotation.y = Math.PI / 4
  roof.castShadow = true
  group.add(at(roof, 0, 6.2, 0.3))
  const clock = new THREE.Mesh(new THREE.CylinderGeometry(0.6, 0.6, 0.12, 24), mat(COLOR.pass))
  clock.rotation.x = Math.PI / 2
  group.add(at(clock, 0, 4.4, 1.32))
  const cap = new THREE.Group()
  cap.add(at(rbox(2.4, 0.14, 2.4, COLOR.navy, 0.05), 0, 0.35, 0))
  cap.add(new THREE.Mesh(new THREE.CylinderGeometry(0.8, 0.9, 0.6, 16), mat(COLOR.navy)))
  cap.add(at(rbox(0.16, 0.8, 0.16, COLOR.pass, 0.05), 1.05, 0, 1.05))
  cap.rotation.z = 0.2
  group.add(at(cap, 0, 9, 0))
  floaters.push({ obj: cap, baseY: 9, amp: 0.35, speed: 1, spin: 0.45, phase: 2 })
  return group
}

function welfareLandmark(floaters: Floater[]) {
  const group = new THREE.Group()
  const gift = new THREE.Group()
  gift.add(rbox(3.2, 3.2, 3.2, COLOR.pink, 0.3))
  gift.add(rbox(3.3, 3.3, 0.55, COLOR.pass, 0.12))
  gift.add(rbox(0.55, 3.3, 3.3, COLOR.pass, 0.12))
  for (const side of [-1, 1]) {
    const bow = new THREE.Mesh(new THREE.TorusGeometry(0.55, 0.2, 10, 20), mat(COLOR.pass))
    bow.rotation.set(0, side * 0.6, side * 0.9)
    gift.add(at(bow, side * 0.55, 2, 0))
  }
  group.add(at(gift, 0, 4.4, 0))
  floaters.push({ obj: gift, baseY: 4.4, amp: 0.45, speed: 0.9, spin: 0.35, phase: 3 })
  group.add(at(rbox(1.4, 1.4, 1.4, COLOR.sky, 0.18), 3.2, 0.7, 1.4))
  group.add(at(rbox(1.1, 1.1, 1.1, COLOR.lime, 0.16), -3, 0.55, 1.8))
  return group
}

function participationLandmark(floaters: Floater[]) {
  const group = new THREE.Group()
  group.add(at(rbox(4.6, 1.2, 3.4, COLOR.white), 0, 0.6, 0))
  const megaphone = new THREE.Group()
  const horn = new THREE.Mesh(new THREE.CylinderGeometry(1.25, 0.45, 2.6, 20, 1, true), mat(COLOR.lavender))
  horn.material.side = THREE.DoubleSide
  horn.castShadow = true
  megaphone.add(horn)
  megaphone.add(at(rbox(0.9, 1.1, 0.9, COLOR.navy, 0.15), 0, -1.6, 0))
  megaphone.rotation.set(0, 0, -1.1)
  group.add(at(megaphone, 0, 3.4, 0))
  for (const [x, color] of [[-3.4, COLOR.coral], [3.4, COLOR.lime]] as const) {
    group.add(at(new THREE.Mesh(new THREE.CylinderGeometry(0.08, 0.08, 4, 6), mat(COLOR.navy)), x, 2, 0.6))
    const flag = rbox(1.4, 0.9, 0.08, color, 0.04)
    group.add(at(flag, x + 0.72, 3.5, 0.6))
  }
  const bubble = new THREE.Group()
  bubble.add(rbox(2.6, 1.6, 0.5, COLOR.white, 0.4))
  for (let i = -1; i <= 1; i++) bubble.add(at(rbox(0.3, 0.3, 0.12, COLOR.blue, 0.1), i * 0.6, 0, 0.28))
  group.add(at(bubble, 2.4, 7, 0))
  floaters.push({ obj: bubble, baseY: 7, amp: 0.3, speed: 1.3, spin: 0, phase: 4 })
  return group
}

// 길 끝의 문: 마을을 다 둘러본 뒤 다음 단계로 나아가는 느낌을 준다
function gate() {
  const group = new THREE.Group()
  for (const x of [-5.5, 5.5]) {
    group.add(at(rbox(1.6, 10, 1.6, COLOR.white), x, 5, 0))
    group.add(at(rbox(1.8, 0.5, 1.8, COLOR.blue, 0.12), x, 0.25, 0))
  }
  group.add(at(rbox(14, 1.6, 2, COLOR.pass, 0.3), 0, 10.6, 0))
  group.add(at(rbox(9, 0.5, 2.1, COLOR.navy, 0.15), 0, 10.6, 0.05))
  return group
}

const LANDMARKS = [jobLandmark, housingLandmark, educationLandmark, welfareLandmark, participationLandmark]

function passCard() {
  const group = new THREE.Group()
  group.add(rbox(1.7, 1.06, 0.08, COLOR.pass, 0.04))
  group.add(at(rbox(0.9, 0.1, 0.02, COLOR.navy, 0.01), -0.25, 0.22, 0.05))
  group.add(at(rbox(0.55, 0.08, 0.02, COLOR.navy, 0.01), -0.42, 0.06, 0.05))
  for (let i = 0; i < 7; i++) group.add(at(rbox(0.04 + (i % 3) * 0.03, 0.26, 0.02, COLOR.navy, 0.005), 0.25 + i * 0.09, -0.3, 0.05))
  group.traverse((o) => {
    if (o instanceof THREE.Mesh) o.castShadow = false
  })
  return group
}

interface Key {
  pos: THREE.Vector3
  look: THREE.Vector3
}

// 넓은 화면은 왼쪽에 카드가 뜨므로 건물이 오른쪽에 보이게, 좁은 화면은 가운데 보이게 카메라를 둔다
function keyframes(narrow: boolean): Key[] {
  const keys: Key[] = [{ pos: new THREE.Vector3(0, 34, 48), look: new THREE.Vector3(0, 22, -10) }]
  for (let i = 0; i < 5; i++) {
    const z = -STATION_GAP * i
    keys.push(
      narrow
        ? { pos: new THREE.Vector3(LANDMARK_X - 2, 12, z + 26), look: new THREE.Vector3(LANDMARK_X + 1, 0.5, z + 9) }
        : { pos: new THREE.Vector3(-3, 6.5, z + 17), look: new THREE.Vector3(4.2, 3.4, z) },
    )
  }
  // 마지막에는 길 끝의 문을 향해 앞으로 나아간다
  keys.push({ pos: new THREE.Vector3(0, 12, GATE_Z + 38), look: new THREE.Vector3(0, 18, GATE_Z) })
  return keys
}

const ease = (f: number) => f * f * (3 - 2 * f)

export function createVillage(canvas: HTMLCanvasElement, { getStop, lowPower, reducedMotion }: VillageOptions): Village {
  const renderer = new THREE.WebGLRenderer({ canvas, antialias: !lowPower, alpha: true, powerPreference: 'high-performance' })
  renderer.setPixelRatio(Math.min(window.devicePixelRatio, lowPower ? 1.5 : 2))
  renderer.shadowMap.enabled = !lowPower
  renderer.shadowMap.type = THREE.PCFSoftShadowMap

  const scene = new THREE.Scene()
  // 하늘은 CSS 그라데이션이 맡고, 먼 곳은 하늘 아래쪽 색으로 흐려진다
  scene.fog = new THREE.Fog('#e4eeff', 70, 210)
  const camera = new THREE.PerspectiveCamera(45, 1, 0.5, 420)

  scene.add(new THREE.HemisphereLight('#e6efff', '#b7d69f', 1.8))
  const sun = new THREE.DirectionalLight('#ffffff', 2.2)
  sun.castShadow = true
  sun.shadow.mapSize.set(2048, 2048)
  Object.assign(sun.shadow.camera, { left: -30, right: 30, top: 30, bottom: -30, near: 1, far: 120 })
  sun.shadow.bias = -0.0004
  scene.add(sun, sun.target)

  const rand = random(7)
  const floaters: Floater[] = []
  const tiles = tileTexture()
  const lastZ = -STATION_GAP * 4

  const ground = new THREE.Mesh(new THREE.PlaneGeometry(700, 900), mat(COLOR.grass))
  ground.rotation.x = -Math.PI / 2
  ground.position.set(0, 0, -150)
  ground.receiveShadow = true
  scene.add(ground)

  const roadLength = -GATE_Z + 50
  const roadTiles = tiles.clone()
  roadTiles.repeat.set(4, roadLength / 2)
  const road = new THREE.Mesh(
    new RoundedBoxGeometry(8, 0.5, roadLength, 2, 0.2),
    new THREE.MeshStandardMaterial({ map: roadTiles, roughness: 0.6 }),
  )
  road.receiveShadow = true
  const roadCenterZ = 25 - roadLength / 2
  scene.add(at(road, 0, 0.25, roadCenterZ))
  scene.add(at(rbox(0.3, 0.08, roadLength, COLOR.blue, 0.03), -2.6, 0.54, roadCenterZ))
  scene.add(at(gate(), 0, 0.5, GATE_Z))

  LANDMARKS.forEach((build, i) => {
    const z = -STATION_GAP * i
    const plazaTiles = tiles.clone()
    plazaTiles.repeat.set(6, 6)
    const plaza = new THREE.Mesh(
      new RoundedBoxGeometry(13, 0.7, 13, 2, 0.3),
      new THREE.MeshStandardMaterial({ map: plazaTiles, roughness: 0.6 }),
    )
    plaza.receiveShadow = true
    scene.add(at(plaza, LANDMARK_X + 1, 0.35, z))
    scene.add(at(rbox(LANDMARK_X - 3, 0.08, 0.3, COLOR.blue, 0.03), (LANDMARK_X - 3) / 2 + 0.4, 0.54, z + 4))
    scene.add(at(build(floaters), LANDMARK_X + 1, 0.7, z))
  })

  for (let i = 0; i < (lowPower ? 34 : 80); i++) {
    const left = rand() < 0.5
    const x = left ? -9 - rand() * 30 : 17 + rand() * 30
    scene.add(at(tree(rand), x, 0, 30 - rand() * (-lastZ + 80)))
  }
  for (let i = 0; i < 10; i++) {
    const left = i % 2 === 0
    const hill = rbox(24 + rand() * 20, 10 + rand() * 14, 18 + rand() * 10, COLOR.hill, 3)
    hill.castShadow = false
    scene.add(at(hill, left ? -70 - rand() * 20 : 75 + rand() * 20, 4, 20 - i * 26))
  }
  // 첫 화면의 구름층과, 마을 둘레를 떠다니는 낮은 구름
  for (let i = 0; i < (lowPower ? 14 : 26); i++) {
    const c = cloud(rand, 1.2 + rand() * 0.8)
    scene.add(at(c, (rand() - 0.5) * 80, 15 + rand() * 9, 30 - rand() * 50))
  }
  for (let i = 0; i < (lowPower ? 8 : 16); i++) {
    const c = cloud(rand, 0.8 + rand() * 0.5)
    const left = rand() < 0.5
    scene.add(at(c, left ? -16 - rand() * 20 : 24 + rand() * 20, 9 + rand() * 6, 10 - rand() * (-lastZ + 120)))
  }
  const cubeColors = [COLOR.blue, COLOR.lime, COLOR.sky, COLOR.pass]
  for (let i = 0; i < (lowPower ? 14 : 30); i++) {
    const size = 0.4 + rand() * 0.7
    const cube = rbox(size, size, size, cubeColors[i % cubeColors.length])
    const y = 3 + rand() * 9
    scene.add(at(cube, (rand() - 0.4) * 36, y, 20 - rand() * (-lastZ + 60)))
    floaters.push({ obj: cube, baseY: y, amp: 0.4, speed: 0.6 + rand(), spin: 0.3 + rand() * 0.6, phase: rand() * 6 })
  }

  const card = passCard()
  scene.add(card)

  let keys = keyframes(false)
  let narrow = false
  let current = getStop()
  let active = true
  let raf = 0
  const pos = new THREE.Vector3()
  const look = new THREE.Vector3()
  const offset = new THREE.Vector3()
  const tilt = new THREE.Quaternion()
  const euler = new THREE.Euler()

  function placeCamera(stop: number) {
    const k = Math.min(Math.floor(stop), STOP_COUNT - 2)
    const f = ease(Math.min(Math.max(stop - k, 0), 1))
    pos.lerpVectors(keys[k].pos, keys[k + 1].pos, f)
    look.lerpVectors(keys[k].look, keys[k + 1].look, f)
    camera.position.copy(pos)
    camera.lookAt(look)
    sun.position.set(look.x + 18, look.y + 32, look.z + 14)
    sun.target.position.copy(look)
  }

  function placeCard(time: number) {
    const bob = reducedMotion ? 0 : Math.sin(time * 1.4) * 0.08
    offset.set(narrow ? 1.5 : 3.1, (narrow ? 3.4 : 1.35) + bob, narrow ? -11 : -10).applyQuaternion(camera.quaternion)
    card.position.copy(camera.position).add(offset)
    euler.set(-0.25 + bob, -0.45 + (reducedMotion ? 0 : Math.sin(time * 0.7) * 0.12), 0.12)
    tilt.setFromEuler(euler)
    card.quaternion.copy(camera.quaternion).multiply(tilt)
  }

  function resize() {
    const { clientWidth: w, clientHeight: h } = canvas
    if (!w || !h) return
    renderer.setSize(w, h, false)
    camera.aspect = w / h
    narrow = camera.aspect < 0.9
    camera.fov = narrow ? 58 : 45
    camera.updateProjectionMatrix()
    keys = keyframes(narrow)
  }

  function frame(ms: number) {
    raf = requestAnimationFrame(frame)
    const time = ms / 1000
    // 스크롤을 바로 따라가지 않고 조금씩 다가가서 미끄러지듯 움직인다
    const target = Math.min(Math.max(getStop(), 0), STOP_COUNT - 1)
    current = reducedMotion ? target : current + (target - current) * 0.075
    placeCamera(current)
    if (!reducedMotion) {
      for (const f of floaters) {
        f.obj.position.y = f.baseY + Math.sin(time * f.speed + f.phase) * f.amp
        f.obj.rotation.y = time * f.spin + f.phase
      }
    }
    placeCard(time)
    renderer.render(scene, camera)
  }

  function start() {
    if (!raf && active && !document.hidden) raf = requestAnimationFrame(frame)
  }
  function stop() {
    cancelAnimationFrame(raf)
    raf = 0
  }
  const onVisibility = () => (document.hidden ? stop() : start())
  document.addEventListener('visibilitychange', onVisibility)
  const observer = new ResizeObserver(resize)
  observer.observe(canvas)
  resize()
  start()

  return {
    setActive(next) {
      active = next
      if (active) start()
      else stop()
    },
    dispose() {
      stop()
      observer.disconnect()
      document.removeEventListener('visibilitychange', onVisibility)
      scene.traverse((o) => {
        if (!(o instanceof THREE.Mesh)) return
        o.geometry.dispose()
        const material = o.material as THREE.MeshStandardMaterial
        material.map?.dispose()
        material.dispose()
      })
      materials.clear()
      tiles.dispose()
      renderer.dispose()
    },
  }
}
