// Ders 1 örnekleri: küme, yetim piksel, çapraz bağlantı, eğri, 1 px çizgi, dış hat.
import { Tuval, hex, kure, elips, temizle } from './lib.mjs'
import { P, T, hatIc, kosesiz, top } from './araclar.mjs'

// ----- elma (küme ve dış hat örnekleri) -----
const ELMA = ['#5e1a33', '#a52a3a', '#dd4a3e', '#ff8f6b']
const SAP = '#6b3b22', YAPRAK = '#4fa34a', YAPRAK_K = '#2f6e3b'
const ELMA_HAT = '#3b0f24'
function elmaGovde() {
  const m = new Tuval(16, 16)
  elips(m, 8, 9.5, 6.6, 6.1, 1)
  m.koy(7, 3, 0); m.koy(8, 3, 0) // üstteki çukur
  const t = new Tuval(16, 16)
  kure(t, 8, 9.5, 6.6, 6.1, ELMA, { esik: [0.36, 0.62, 0.86], isik: [-0.55, -0.75, 0.45] })
  for (let i = 0; i < t.p.length; i++) if (!m.p[i]) t.p[i] = 0
  temizle(t)
  return t
}
function elmaUst(t) {
  const u = P(16, 16, `
1: 8x
2: 8x
1: 10-11y
2: 9-12y
3: 10-11Y
`, { x: SAP, y: YAPRAK, Y: YAPRAK_K })
  return t.bas(u)
}
export const elma = () => elmaUst(kosesiz(elmaGovde(), ELMA_HAT))
export const ELMA_RENK = { ELMA, SAP, YAPRAK, YAPRAK_K, ELMA_HAT }

/** Gürültülü elma: aynı çizime rastgele dağılmış tek pikseller (sabit tohumla). */
export function elmaGurultu() {
  const t = elma()
  let s = 7
  const r = () => { s = (s * 16807) % 2147483647; return s / 2147483647 }
  for (let y = 4; y < 16; y++) for (let x = 0; x < 16; x++) {
    const c = t.al(x, y)
    const i = ELMA.findIndex((e) => hex(e) === c)
    if (i < 0 || r() > 0.22) continue
    const j = Math.max(0, Math.min(ELMA.length - 1, i + (r() < 0.5 ? -1 : 1)))
    t.koy(x, y, hex(ELMA[j]))
  }
  return t
}

// ----- mantar (yetim piksel) -----
const MP = { r: '#d9503f', R: '#9c2f3a', L: '#f2845a', w: '#f7e6c4', s: '#f2dcb0', S: '#c9a57e', e: '#2a1a33', W: '#ffffff', x: '#2a1a33' }
const MANTAR = `
2: 5-10r
3: 3-12r
4: 2-13r
5-7: 1-14r
8: 2-13R
9-13: 3-12s
14: 4-11s
3: 4-6L
4: 3-4L
5: 2L
5-7: 13-14R
6-7: 12R
9-14: 10-11S
9: 3-12S
10-11: 5-6e 9-10e
12: 7-8S
`
const LEKE_TEMIZ = `
3: 8-9w
4: 8-10w
5-6: 4-5w
6-7: 10-11w
`
const LEKE_YETIM = `
3: 9w
5: 5w
6: 10w
7: 7w
4: 12w
`
export const MANTAR_HAT = '#3a1424'
function mantar(lekeler, parilti) {
  let t = P(16, 16, MANTAR + lekeler + (parilti ? '10: 5W 9W' : ''), MP)
  t = kosesiz(t, MANTAR_HAT)
  return hatIc(t, MANTAR_HAT)
}
export const mantarTemiz = () => mantar(LEKE_TEMIZ, true)
export function mantarYetim() {
  const t = mantar(LEKE_YETIM, false)
  for (const [x, y] of [[14, 2], [1, 11], [13, 13], [0, 4]]) t.koy(x, y, hex(MANTAR_HAT))
  return t
}
export const MANTAR_PARILTI = [[5, 10], [9, 10]]

// ----- çapraz bağlantı: top üstünde parlak nokta -----
const MAVI = ['#26265e', '#3a4fa8', '#5b86e0', '#a6d3ff']
const MAVI_HAT = '#191a3d'
function mavitop(parlak) {
  let t = top(16, 16, 8, 8, 6.8, MAVI.slice(0, 3), { esik: [0.4, 0.72] })
  t = kosesiz(t, MAVI_HAT)
  t = hatIc(t, MAVI_HAT)
  for (const [x, y] of parlak) t.koy(x, y, hex(MAVI[3]))
  return t
}
export const topCapraz = () => mavitop([[4, 4], [5, 5], [6, 4], [4, 6], [6, 6]])
export const topYanyana = () => mavitop([[4, 4], [5, 4], [4, 5], [5, 5], [6, 4]])

// ----- eğri: parça boyları -----
const CIZGI = '#2b2340'
function egri(H, V, x = 0, y = 1) {
  const t = new Tuval(16, 16), c = hex(CIZGI)
  for (const h of H) { for (let i = 0; i < h; i++) t.koy(x + i, y, c); x += h; y += 1 }
  for (const v of V) { for (let i = 0; i < v; i++) t.koy(x, y + i, c); y += v; x += 1 }
  return t
}
export const egriKirik = () => egri([4, 1, 3, 1, 2, 2], [1, 3, 1, 3, 2], 0, 1)
export const egriDuzgun = () => egri([5, 3, 2, 1, 1], [1, 2, 3, 4], 1, 1)

// ----- 1 px çizgi: madeni para -----
const ALTIN = { a: '#f5c04a', A: '#c98a2b', y: '#fff0a8' }
const PARA_HAT = '#4a2a1a'
function paraTaban() {
  const t = new Tuval(16, 16)
  elips(t, 8, 8, 6.9, 6.9, hex(ALTIN.a))
  return kosesiz(t, PARA_HAT)
}
function paraIc(t) {
  // iç halka ve yıldız benzeri basit kabartma
  const ic = P(16, 16, `
5: 7-8A
6: 6-9A
7-8: 5-10A
9: 6-9A
10: 7-8A
6: 7-8y
7: 6-7y
`, { A: ALTIN.A, y: ALTIN.y })
  return t.bas(ic)
}
export const paraTemiz = () => paraIc(hatIc(paraTaban(), PARA_HAT))
export function paraKalin() {
  const t = paraTemiz(), c = hex(PARA_HAT)
  // hattı yer yer iki piksele kalınlaştır: köşelerde 2x2 bloklar ve L köşeler
  for (const [x, y] of [[3, 3], [4, 3], [3, 4], [11, 3], [12, 4], [12, 3], [3, 11], [3, 12], [4, 12], [12, 12], [11, 12], [2, 7], [2, 8], [13, 7], [13, 8], [7, 2], [8, 2]]) t.koy(x, y, c)
  return t
}
export const PARA_HAT_RENK = PARA_HAT

// ----- dış hat: yok / siyah / seçici -----
export const elmaHatsiz = () => elma()
export const elmaSiyah = () => elmaUst(hatIc(kosesiz(elmaGovde(), ELMA_HAT), '#120c14'))
export function elmaSecici() {
  const g = kosesiz(elmaGovde(), ELMA_HAT)
  const t = hatIc(g, null, (x, y) => {
    const isikli = !g.al(x - 1, y) || !g.al(x, y - 1)
    const golgeli = !g.al(x + 1, y) || !g.al(x, y + 1)
    return isikli && !golgeli ? ELMA[1] : ELMA_HAT
  })
  return elmaUst(temizHalka(t, g))
}
// Halkadaki tek kalan pikseli komşu hat rengine çevir (seçici hatta kopuk tek piksel kalmasın).
function temizHalka(t, g) {
  const k = t.kopya()
  for (let y = 0; y < t.h; y++) for (let x = 0; x < t.w; x++) {
    const c = k.al(x, y); if (!c || c === g.al(x, y)) continue
    const kom = [[-1, 0], [1, 0], [0, -1], [0, 1], [-1, -1], [1, -1], [-1, 1], [1, 1]].map(([a, b]) => k.al(x + a, y + b))
    if (kom.includes(c)) continue
    const alt = [hex(ELMA[1]), hex(ELMA_HAT)].find((v) => v !== c && kom.includes(v))
    if (alt) k.koy(x, y, alt)
  }
  return k
}
