// Ders 4 örnekleri: siluet, tanınma öğesi, tehlike dili, çizim sırası, model sheet.
import { Tuval, hex, elips, kure, temizle } from './lib.mjs'
import { T, P, siluet, hatIc, kosesiz, kutular } from './araclar.mjs'
import { fistikSiluet, fistikHat, FP, F_HAT, AGIZ } from './fistik.mjs'
import { poyrazSiluet, poyrazSadeSiluet } from './poyraz.mjs'

const SIL = '#3a3350'

/** Üçgen doldur (piksel merkezleri). */
function ucgen(t, a, b, c, renk) {
  const [x0, x1] = [Math.min(a[0], b[0], c[0]), Math.max(a[0], b[0], c[0])], [y0, y1] = [Math.min(a[1], b[1], c[1]), Math.max(a[1], b[1], c[1])]
  const s = (p, q, r) => (p[0] - r[0]) * (q[1] - r[1]) - (q[0] - r[0]) * (p[1] - r[1])
  for (let y = Math.floor(y0); y <= y1; y++) for (let x = Math.floor(x0); x <= x1; x++) {
    const p = [x + 0.5, y + 0.5], d1 = s(p, a, b), d2 = s(p, b, c), d3 = s(p, c, a)
    if (!((d1 < 0 || d2 < 0 || d3 < 0) && (d1 > 0 || d2 > 0 || d3 > 0))) t.koy(x, y, renk)
  }
  return t
}

// ----- balçık: yuvarlak (dost) ve dikenli (tehlike) -----
const DOST = { rampa: ['#9a5228', '#d98a2f', '#f6bd4c', '#ffe7a3'], hat: '#4a2418' }
const TEHLIKE = { rampa: ['#2a0a14', '#5e1424', '#9a2a2e', '#d0553a'], hat: '#16060c' }
function govde(dikenli) {
  const m = new Tuval(32, 32), c = 1
  elips(m, 16, 22, 12.4, 9.6, c)
  for (let x = 0; x < 32; x++) m.koy(x, 30, 0), m.koy(x, 31, 0)
  if (dikenli) {
    // dikenler geriye (sola) yatık
    ucgen(m, [4, 24], [7, 17], [0, 15], c)
    ucgen(m, [7, 17], [12, 14], [3, 8], c)
    ucgen(m, [12, 14], [18, 13], [10, 4], c)
    ucgen(m, [18, 13], [23, 15], [19, 6], c)
  }
  return m
}
function balcik(dikenli) {
  const pal = dikenli ? TEHLIKE : DOST
  const m = kosesiz(govde(dikenli), pal.hat)
  const t = new Tuval(32, 32)
  kure(t, 15, 18, 15, 13, pal.rampa, { esik: [0.3, 0.55, 0.82], isik: [-0.5, -0.65, 0.55] })
  for (let i = 0; i < t.p.length; i++) if (!m.p[i]) t.p[i] = 0
  temizle(t)
  const yuz = dikenli
    ? P(32, 32, `
18: 10-12e 19-21e
19: 11-12e 19-20e
23: 12-19d
24: 13-18d
24-25: 14w 17w
`, { e: '#ffcf3a', d: '#16060c', w: '#f4ead8' })
    : P(32, 32, `
17-19: 11-12e 19-20e
17: 11W 19W
22: 15-16e
21: 14e 17e
`, { e: '#2a1a24', W: '#ffffff' })
  t.bas(yuz)
  return hatIc(t, pal.hat)
}
export const BALCIK_PARILTI = [[11, 17], [19, 17]]
export const tehlike = () => [balcik(false), balcik(true)]

// ----- siluetler -----
const ortala = (k, w, h) => { const t = new Tuval(32, 32); t.bas(k, Math.floor((32 - w) / 2), 32 - h - 1); return t }
export const siluetler = () => [ortala(fistikSiluet(), 16, 16), poyrazSiluet(), siluet(balcik(true), SIL)]
export const taninma = () => [poyrazSadeSiluet(), poyrazSiluet()]

// ----- model sheet: Fıstık -----
function kirp(t, y0, y1) { const k = new Tuval(t.w, t.h); for (let y = y0; y <= y1; y++) for (let x = 0; x < t.w; x++) k.koy(x, y - y0, t.al(x, y)); return k }
export function modelSheet(kirpik = false) {
  const t = new Tuval(64, 32)
  t.bas(fistikHat(kirpik ? 'kapali' : 'acik'), 0, 0)
  t.bas(fistikSiluet(), 16, 0)
  kutular(t, [FP.m, FP.t, FP.a, F_HAT], 35, 5, 5, 2)
  const ifadeler = [
    fistikHat('mutlu', AGIZ.mutlu, '.mmmmmmnnmmtttm.'),
    fistikHat('acik', AGIZ.sasir, '.mmmmmmnnmmtttm.'),
    fistikHat('kizgin'),
  ]
  ifadeler.forEach((f, i) => t.bas(kirp(f, 4, 15), i * 16, 19))
  return t
}
export const modelKareleri = () => [modelSheet(false), modelSheet(true)]
void T
