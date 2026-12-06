// Pixel+ örnek üretici: ortak araçlar (tuval, ızgara okuma, basit çizim, PNG, öz denetim).
import zlib from 'node:zlib'

export const hex = (s) => (0xff000000 | parseInt(s.slice(1), 16)) >>> 0
export const hexYaz = (c) => '#' + (c & 0xffffff).toString(16).padStart(6, '0')

export class Tuval {
  constructor(w, h) { this.w = w; this.h = h; this.p = new Uint32Array(w * h) }
  al(x, y) { return x < 0 || y < 0 || x >= this.w || y >= this.h ? 0 : this.p[y * this.w + x] }
  koy(x, y, c) { if (x >= 0 && y >= 0 && x < this.w && y < this.h) this.p[y * this.w + x] = c >>> 0 }
  kopya() { const t = new Tuval(this.w, this.h); t.p.set(this.p); return t }
  /** Başka tuvali (saydam olmayan pikselleri) üstüne koy. */
  bas(d, ox = 0, oy = 0) {
    for (let y = 0; y < d.h; y++) for (let x = 0; x < d.w; x++) { const c = d.al(x, y); if (c) this.koy(x + ox, y + oy, c) }
    return this
  }
  esle(fn) { for (let i = 0; i < this.p.length; i++) if (this.p[i]) this.p[i] = fn(this.p[i]) >>> 0; return this }
  renkler() { const s = new Set(); for (const c of this.p) if (c) s.add(c); return s }
  esit(d) { if (d.w !== this.w || d.h !== this.h) return false; for (let i = 0; i < this.p.length; i++) if (this.p[i] !== d.p[i]) return false; return true }
}

/**
 * Metin ızgarası: her satır bir piksel satırı, her harf palette bir renk, '.' saydam.
 * Palet değeri '#rrggbb' ya da { renk, taban, hat } (taban: düz renk adımındaki karşılığı, hat: dış hat pikseli).
 */
export function satirlar(metin) {
  return metin.split('\n').map((s) => s.trim()).filter((s) => s.length)
}

export function renkOf(palet, ch) {
  const v = palet[ch]
  if (v === undefined) throw new Error(`Palette olmayan harf: '${ch}'`)
  return hex(typeof v === 'string' ? v : v.renk)
}

export function izgaraCiz(sat, palet, w, h, ad = '?') {
  const t = new Tuval(w ?? sat[0].length, h ?? sat.length)
  if (sat.length !== t.h) throw new Error(`${ad}: ${sat.length} satır var, ${t.h} bekleniyor`)
  sat.forEach((s, y) => {
    if (s.length !== t.w) throw new Error(`${ad}: satır ${y} uzunluğu ${s.length}, ${t.w} bekleniyor: ${s}`)
    for (let x = 0; x < s.length; x++) if (s[x] !== '.') t.koy(x, y, renkOf(palet, s[x]))
  })
  return t
}

// ---------- basit çizim ----------
export function elips(t, cx, cy, rx, ry, c) {
  for (let y = 0; y < t.h; y++) for (let x = 0; x < t.w; x++) {
    const dx = (x + 0.5 - cx) / rx, dy = (y + 0.5 - cy) / ry
    if (dx * dx + dy * dy <= 1) t.koy(x, y, c)
  }
  return t
}

/** Küre gölgesi: rampa koyudan açığa; esik: her rampa adımına geçiş eşikleri (0-1 arası ışık değeri). */
export function kure(t, cx, cy, rx, ry, rampa, { isik = [-0.6, -0.7, 0.6], esik, maske } = {}) {
  const L = norm(isik)
  const n = rampa.length
  esik = esik ?? Array.from({ length: n - 1 }, (_, i) => (i + 1) / n)
  for (let y = 0; y < t.h; y++) for (let x = 0; x < t.w; x++) {
    const dx = (x + 0.5 - cx) / rx, dy = (y + 0.5 - cy) / ry
    const d = dx * dx + dy * dy
    if (d > 1) continue
    if (maske && !maske(x, y)) continue
    const nz = Math.sqrt(1 - d)
    let v = dx * L[0] + dy * L[1] + nz * L[2]
    v = Math.max(0, Math.min(1, (v + 1) / 2))
    let i = 0
    while (i < esik.length && v >= esik[i]) i++
    t.koy(x, y, hex(rampa[i]))
  }
  return t
}

export function norm(v) { const l = Math.hypot(...v); return v.map((a) => a / l) }

/** Saydama komşu (4 yön) pikselleri dış hat rengine çevirir. renkFn(x,y) verilirse her piksel için renk seçer. */
export function hatCek(t, renk, renkFn) {
  const halka = []
  for (let y = 0; y < t.h; y++) for (let x = 0; x < t.w; x++) {
    if (!t.al(x, y)) continue
    if (!t.al(x - 1, y) || !t.al(x + 1, y) || !t.al(x, y - 1) || !t.al(x, y + 1)) halka.push([x, y])
  }
  for (const [x, y] of halka) t.koy(x, y, renkFn ? renkFn(x, y) : renk)
  return t
}

/** Yetim pikselleri (4 komşusunda aynı renk yok) komşu çoğunluğunun rengine çevirir. Yalnız iç gölge temizliği için. */
export function temizle(t, { tekrar = 3, dokunma } = {}) {
  for (let k = 0; k < tekrar; k++) {
    let degisti = false
    const s = t.kopya()
    for (let y = 0; y < t.h; y++) for (let x = 0; x < t.w; x++) {
      const c = s.al(x, y)
      if (!c || (dokunma && dokunma(c))) continue
      const kom = [s.al(x - 1, y), s.al(x + 1, y), s.al(x, y - 1), s.al(x, y + 1)].filter((v) => v && !(dokunma && dokunma(v)))
      if (kom.includes(c) || !kom.length) continue
      const say = new Map(); kom.forEach((v) => say.set(v, (say.get(v) || 0) + 1))
      const en = [...say.entries()].sort((a, b) => b[1] - a[1])[0][0]
      t.koy(x, y, en); degisti = true
    }
    if (!degisti) break
  }
  return t
}

/** Bresenham çizgisi; kalin=2 ise 2x2 fırça. */
export function cizgi(t, x0, y0, x1, y1, c, kalin = 1) {
  x0 = Math.round(x0); y0 = Math.round(y0); x1 = Math.round(x1); y1 = Math.round(y1)
  const dx = Math.abs(x1 - x0), sx = x0 < x1 ? 1 : -1, dy = -Math.abs(y1 - y0), sy = y0 < y1 ? 1 : -1
  let e = dx + dy
  for (;;) {
    for (let a = 0; a < kalin; a++) for (let b = 0; b < kalin; b++) t.koy(x0 + a, y0 + b, c)
    if (x0 === x1 && y0 === y1) break
    const e2 = 2 * e
    if (e2 >= dy) { e += dy; x0 += sx }
    if (e2 <= dx) { e += dx; y0 += sy }
  }
  return t
}

export function dikdortgen(t, x, y, w, h, c) { for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) t.koy(x + i, y + j, c); return t }

// ---------- PNG ----------
const CRC = (() => { const a = new Uint32Array(256); for (let n = 0; n < 256; n++) { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; a[n] = c >>> 0 } return a })()
function crc32(buf) { let c = 0xffffffff; for (const b of buf) c = CRC[(c ^ b) & 0xff] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0 }
function parca(tip, veri) {
  const b = Buffer.alloc(12 + veri.length)
  b.writeUInt32BE(veri.length, 0); b.write(tip, 4, 'ascii'); veri.copy(b, 8)
  b.writeUInt32BE(crc32(b.subarray(4, 8 + veri.length)), 8 + veri.length)
  return b
}
export function png(t) {
  const ham = Buffer.alloc(t.h * (1 + t.w * 4))
  let o = 0
  for (let y = 0; y < t.h; y++) {
    ham[o++] = 0
    for (let x = 0; x < t.w; x++) {
      const c = t.al(x, y)
      ham[o++] = (c >>> 16) & 255; ham[o++] = (c >>> 8) & 255; ham[o++] = c & 255; ham[o++] = c >>> 24
    }
  }
  const ihdr = Buffer.alloc(13)
  ihdr.writeUInt32BE(t.w, 0); ihdr.writeUInt32BE(t.h, 4); ihdr[8] = 8; ihdr[9] = 6
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), parca('IHDR', ihdr), parca('IDAT', zlib.deflateSync(ham, { level: 9 })), parca('IEND', Buffer.alloc(0))])
}

// ---------- öz denetim ----------
const K4 = [[-1, 0], [1, 0], [0, -1], [0, 1]]
const K8 = [...K4, [-1, -1], [1, -1], [-1, 1], [1, 1]]

/** Yetim: 8 komşusunun hiçbiri aynı renk olmayan opak piksel. capraz: 4 komşuda eşi yok ama çaprazda var. */
export function yetimler(t) {
  const yetim = [], capraz = []
  for (let y = 0; y < t.h; y++) for (let x = 0; x < t.w; x++) {
    const c = t.al(x, y); if (!c) continue
    if (K4.some(([a, b]) => t.al(x + a, y + b) === c)) continue
    if (K8.some(([a, b]) => t.al(x + a, y + b) === c)) capraz.push([x, y]); else yetim.push([x, y])
  }
  return { yetim, capraz }
}

/** Dışarıya bağlı olmayan kapalı saydam alanlar (4 yönlü dolgu). */
export function bosAlanlar(t) {
  const dis = new Uint8Array(t.w * t.h), yig = []
  for (let x = 0; x < t.w; x++) { yig.push([x, 0], [x, t.h - 1]) }
  for (let y = 0; y < t.h; y++) { yig.push([0, y], [t.w - 1, y]) }
  while (yig.length) {
    const [x, y] = yig.pop()
    if (x < 0 || y < 0 || x >= t.w || y >= t.h) continue
    const i = y * t.w + x
    if (dis[i] || t.p[i]) continue
    dis[i] = 1
    for (const [a, b] of K4) yig.push([x + a, y + b])
  }
  const kapali = []
  for (let y = 0; y < t.h; y++) for (let x = 0; x < t.w; x++) if (!t.al(x, y) && !dis[y * t.w + x]) kapali.push([x, y])
  return kapali
}

/** Dış halka (saydama 4 komşu) içinde hat rengiyle 2x2 blok ve L köşe. */
export function ciftHat(t, hatRenkleri) {
  const halka = (x, y) => t.al(x, y) && (!t.al(x - 1, y) || !t.al(x + 1, y) || !t.al(x, y - 1) || !t.al(x, y + 1))
  const hat = (x, y) => hatRenkleri.has(t.al(x, y))
  const blok = [], L = []
  for (let y = 0; y < t.h; y++) for (let x = 0; x < t.w; x++) {
    if (hat(x, y) && hat(x + 1, y) && hat(x, y + 1) && hat(x + 1, y + 1) &&
      [halka(x, y), halka(x + 1, y), halka(x, y + 1), halka(x + 1, y + 1)].some(Boolean)) blok.push([x, y])
    if (!hat(x, y) || !halka(x, y)) continue
    const c = t.al(x, y)
    const es = (a, b) => t.al(x + a, y + b) === c && halka(x + a, y + b)
    const yat = [es(-1, 0), es(1, 0)].filter(Boolean).length, dik = [es(0, -1), es(0, 1)].filter(Boolean).length
    if (yat === 1 && dik === 1) L.push([x, y])
  }
  return { blok, L }
}

export function bbox(t) {
  let x0 = t.w, y0 = t.h, x1 = -1, y1 = -1
  for (let y = 0; y < t.h; y++) for (let x = 0; x < t.w; x++) if (t.al(x, y)) { x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y) }
  return { x0, y0, x1, y1, w: x1 - x0 + 1, h: y1 - y0 + 1 }
}
