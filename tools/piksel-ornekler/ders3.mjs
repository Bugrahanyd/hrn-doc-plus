// Ders 3 örnekleri: tek ışık, düz yüz, ışık türleri, alttan ışık, dither.
import { Tuval, hex, norm, temizle, elips } from './lib.mjs'
import { hatIc, top, P } from './araclar.mjs'

// ----- küp (eğik izdüşüm: ön yüz, üst yüz, sağ yan) -----
const KUP = { ust: ['#c9d7f2', '#e6eeff'], on: ['#7f95c9'], yan: ['#465a94'], hat: '#1c2240' }
/** yuz(x, y, tur, k): her pikselin rengini seçer; tur 'ust' | 'on' | 'yan', k 0-1 arası yüz içi konum. */
export function kup(yuz, { x0 = 1, y0 = 5, s = 10, d = 4, w = 16, h = 16 } = {}) {
  const t = new Tuval(w, h)
  for (let y = y0; y < y0 + s; y++) for (let x = x0; x < x0 + s; x++) t.koy(x, y, hex(yuz('on', (x - x0) / (s - 1), (y - y0) / (s - 1))))
  for (let k = 1; k <= d; k++) {
    const cx = x0 + s - 1 + k
    for (let y = y0 - k; y <= y0 + s - 1 - k; y++) t.koy(cx, y, hex(yuz('yan', k / d, (y - (y0 - k)) / (s - 1))))
  }
  for (let k = 1; k <= d; k++) {
    const y = y0 - k
    for (let x = x0 + k; x <= x0 + s - 1 + k; x++) t.koy(x, y, hex(yuz('ust', (x - x0 - k) / (s - 1), k / d)))
  }
  return hatIc(t, KUP.hat)
}
const duzYuz = (tur, a, b) => tur === 'ust' ? (b === 1 / 4 ? KUP.ust[1] : KUP.ust[0]) : tur === 'on' ? KUP.on[0] : KUP.yan[0]
export const kupDuz = (o) => kup(duzYuz, o)
// Ters ışık (sağdan): yan yüz açık, ön yüz koyu.
export const kupTers = (o) => kup((tur) => (tur === 'ust' ? KUP.ust[0] : tur === 'on' ? KUP.yan[0] : KUP.on[0]), o)
// Gradyanlı (yanlış): her yüzde 3-4 bant.
const BANT_ON = ['#6d82b8', '#7f95c9', '#93a8d8', '#a7bbe6'], BANT_YAN = ['#2f3f73', '#3b4d85', '#465a94', '#56699f'], BANT_UST = ['#b6c6e8', '#c9d7f2', '#dbe5fa']
export const kupGradyan = (o) => kup((tur, a, b) => {
  if (tur === 'on') return BANT_ON[Math.min(3, Math.floor((1 - a) * 2 + (1 - b) * 2.2))]
  if (tur === 'yan') return BANT_YAN[Math.min(3, Math.floor((1 - b) * 4))]
  return BANT_UST[Math.min(2, Math.floor((1 - a) * 3))]
}, o)

// ----- top -----
const TOP = ['#2b2350', '#4d3f8a', '#7b6bc4', '#b2a6ee']
export const SOL_UST = [-0.5, -0.6, 0.62], SAG = [0.75, -0.3, 0.5]
const topHat = (isik, r = TOP) => hatIc(top(16, 16, 8, 8.5, 6.6, r, { esik: [0.4, 0.65, 0.88], isik }), '#191433')
export const tekIsik = () => [
  (() => { const t = new Tuval(32, 16); t.bas(kupDuz(), 0, 0); t.bas(topHat(SAG), 16, 0); return t })(),
  (() => { const t = new Tuval(32, 16); t.bas(kupDuz(), 0, 0); t.bas(topHat(SOL_UST), 16, 0); return t })(),
]

// ----- ışık türleri: 32x32 top, adım adım -----
const IR = { koyu: '#2a2552', golge: '#453d80', taban: '#6f63b8', acik: '#9d93e0', parlak: '#e2ddff', yansima: '#6b5a9e', zemin: '#1d1a33' }
export function isikTurleri() {
  const cx = 15.5, cy = 14, r = 10
  const L = norm([-0.5, -0.65, 0.58])
  const deger = (x, y) => {
    const dx = (x + 0.5 - cx) / r, dy = (y + 0.5 - cy) / r, d = dx * dx + dy * dy
    if (d > 1) return null
    const nz = Math.sqrt(1 - d)
    return { v: dx * L[0] + dy * L[1] + nz * L[2], dx, dy, d }
  }
  const kare = (adim) => {
    const t = new Tuval(32, 32)
    if (adim >= 4) { elips(t, 18.5, 25.2, 11, 2.6, hex(IR.zemin)) }
    for (let y = 0; y < 32; y++) for (let x = 0; x < 32; x++) {
      const q = deger(x, y); if (!q) continue
      let c = IR.taban
      if (adim >= 1) c = q.v < 0.36 ? IR.golge : IR.taban
      if (adim >= 1 && q.v < -0.05) c = IR.koyu
      if (adim >= 2 && q.v < 0.2 && q.d > 0.6 && q.dy > 0.2 && q.dx > -0.6) c = IR.yansima
      if (adim >= 3 && q.v > 0.55) c = IR.acik
      if (adim >= 3 && q.v > 0.9) c = IR.parlak
      t.koy(x, y, hex(c))
    }
    return temizle(t)
  }
  return [0, 1, 2, 3, 4].map(kare)
}

// ----- alttan ışık: aynı kafa, iki ışık -----
const TEN_UST = ['#4a2f3f', '#8a5658', '#c98c72', '#efc09a', '#ffe3c2']
const TEN_ALT = ['#1b0f24', '#43183a', '#8e3428', '#e0702e', '#ffc35a']
const KAFA_HAT = '#1a0f1c'
function kafa(isik, rampa, alttan) {
  const t = new Tuval(32, 32)
  // kafa
  const L = norm(isik)
  const cx = 16, cy = 16, rx = 10.5, ry = 11.5
  for (let y = 0; y < 32; y++) for (let x = 0; x < 32; x++) {
    const dx = (x + 0.5 - cx) / rx, dy = (y + 0.5 - cy) / ry, d = dx * dx + dy * dy
    if (d > 1) continue
    const v = dx * L[0] + dy * L[1] + Math.sqrt(1 - d) * L[2]
    const i = v < -0.25 ? 0 : v < 0.15 ? 1 : v < 0.5 ? 2 : v < 0.8 ? 3 : 4
    t.koy(x, y, hex(rampa[i]))
  }
  temizle(t)
  // saç (koyu, ışık alan kenarı bir ton açık)
  const sac = alttan ? { s: '#140a1a', S: '#2c1530' } : { s: '#2c1a2a', S: '#5a3442' }
  t.bas(P(32, 32, `
5: 12-19S
6: 9-22S
7: 7-24s
8-9: 6-25s
10: 6-11s 14-18s 21-25s
11: 6-9s 15-17s 23-25s
12: 6-7s 24-25s
6: 9-13s
`, sac))
  // yüz: kaş, göz, burun, ağız. Kaş ve burun gölgesi ışığın yönüne göre yer değiştirir.
  const g = alttan
    ? `13: 10-13x 18-21x
15: 11-12e 19-20e
16: 11-12w 19-20w
14: 15-16x
17: 15-16n
20: 13-18m
19: 14-17x`
    : `13: 10-13b 18-21b
15: 11-12e 19-20e
14: 11-12x 19-20x
18: 15-16x
17: 15-16n
21: 13-18m`
  t.bas(P(32, 32, g, { x: alttan ? rampa[1] : rampa[1], e: '#1a0f1c', w: alttan ? rampa[4] : rampa[3], n: alttan ? rampa[3] : rampa[2], m: '#3a1a28', b: '#2c1a2a' }))
  return hatIc(t, KAFA_HAT)
}
export const alttanIsik = () => [kafa([-0.45, -0.7, 0.55], TEN_UST, false), kafa([0.1, 0.85, 0.5], TEN_ALT, true)]

// ----- dither: gün batımı paneli -----
const GOK = ['#2a2350', '#6b3a78', '#c8556a', '#f2a05a']
function panel(desen) {
  const t = new Tuval(32, 16)
  for (let y = 1; y <= 14; y++) for (let x = 1; x <= 30; x++) {
    if ((x === 1 || x === 30) && (y === 1 || y === 14)) continue
    t.koy(x, y, hex(GOK[desen(x, y)]))
  }
  // tepe silueti
  const tepe = '#160f26'
  for (let x = 1; x <= 30; x++) { const h = Math.round(11.5 + 1.6 * Math.sin(x / 4.2) + 0.8 * Math.sin(x / 1.7 + 1)); for (let y = h; y <= 14; y++) if (t.al(x, y)) t.koy(x, y, hex(tepe)) }
  return t
}
const bant = (y) => (y <= 4 ? 0 : y <= 7 ? 1 : y <= 10 ? 2 : 3)
export const dither = () => [
  panel((x, y) => bant(y)),
  panel((x, y) => { const b = bant(y); if ([5, 8, 11].includes(y) && (x + y) % 2) return b - 1; return b }),
  panel((x, y) => { const b = bant(y); return (x + y) % 2 ? b : Math.min(3, b + 1) }),
]
