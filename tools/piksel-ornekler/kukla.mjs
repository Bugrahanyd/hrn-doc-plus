// Ders 6: detaysız kukla (48x48, ~33 px boy, sağa bakar). Yakın kol/bacak turuncu, uzak kol/bacak mavi
// (eskizde derinliği renkle göstermek). Pozlar açılarla verilir; kod kemikleri çizer, dış hattı ekler.
import { Tuval, hex } from './lib.mjs'
import { hatDis, temizle } from './araclar.mjs'

const RENK = { govde: '#d9d4e6', golge: '#aaa3c2', yakin: '#e9824f', uzak: '#5a78c0', goz: '#24203a', hat: '#24203a' }
const UZ = { uyluk: 8, baldir: 8, ayak: 3, govde: 10.5, kol: 6, onkol: 5.5, bas: 4.6 }
const KAL = { govde: 2.7, uyluk: 1.75, baldir: 1.55, kol: 1.35, onkol: 1.25, ayak: 1.25 }
const YER = 44

const rad = (a) => (a * Math.PI) / 180
const yon = (a) => [Math.sin(rad(a)), Math.cos(rad(a))] // 0 = aşağı, + = ileri
const ekle = (p, d, l) => [p[0] + d[0] * l, p[1] + d[1] * l]

function kapsul(t, a, b, r, renk) {
  const c = hex(renk)
  const [x0, x1] = [Math.floor(Math.min(a[0], b[0]) - r - 1), Math.ceil(Math.max(a[0], b[0]) + r + 1)]
  const [y0, y1] = [Math.floor(Math.min(a[1], b[1]) - r - 1), Math.ceil(Math.max(a[1], b[1]) + r + 1)]
  const dx = b[0] - a[0], dy = b[1] - a[1], L2 = dx * dx + dy * dy || 1
  for (let y = y0; y <= y1; y++) for (let x = x0; x <= x1; x++) {
    const px = x + 0.5, py = y + 0.5
    const k = Math.max(0, Math.min(1, ((px - a[0]) * dx + (py - a[1]) * dy) / L2))
    const qx = a[0] + dx * k - px, qy = a[1] + dy * k - py
    if (qx * qx + qy * qy <= r * r) t.koy(x, y, c)
  }
}

function bacak(kalca, a, b) {
  const diz = ekle(kalca, yon(a), UZ.uyluk)
  const s = a - b
  const bilek = ekle(diz, yon(s), UZ.baldir)
  const ileri = [Math.cos(rad(s)), -Math.sin(rad(s))]
  const parmak = ekle(bilek, ileri, UZ.ayak)
  return { diz, bilek, parmak }
}
function kol(omuz, a, b) {
  const dirsek = ekle(omuz, yon(a), UZ.kol)
  const el = ekle(dirsek, yon(a + b), UZ.onkol)
  return { dirsek, el }
}

/**
 * Poz: { y: [uyluk, diz], u: [uyluk, diz] (yakın/uzak bacak), ky: [kol, dirsek], ku: [kol, dirsek], egim, sek (yukarı +), havada }
 */
export function kukla(p) {
  const egim = p.egim || 0
  // kalça yüksekliği: yere basan pozda en alttaki ayak yere değer
  const altY = (hy) => {
    const k = [24, hy]
    return Math.max(...[p.y, p.u].map(([a, b]) => { const q = bacak(k, a, b); return Math.max(q.bilek[1], q.parmak[1]) + KAL.ayak }))
  }
  let hy = YER + 0.5 - (altY(0))
  if (p.havada) hy = YER + 0.5 - (UZ.uyluk + UZ.baldir + KAL.ayak) - p.havada
  hy -= p.sek || 0
  const kalca = [23 - egim * 0.15, hy]
  const govdeYon = [Math.sin(rad(egim)), -Math.cos(rad(egim))]
  const boyun = ekle(kalca, govdeYon, UZ.govde)
  const bas = ekle(boyun, govdeYon, UZ.bas + 0.6)
  const omuz = ekle(kalca, govdeYon, UZ.govde - 1.6)

  const t = new Tuval(48, 48)
  const bacakCiz = ([a, b], renk) => { const q = bacak(kalca, a, b); kapsul(t, kalca, q.diz, KAL.uyluk, renk); kapsul(t, q.diz, q.bilek, KAL.baldir, renk); kapsul(t, q.bilek, q.parmak, KAL.ayak, renk) }
  const kolCiz = ([a, b], renk) => { const q = kol(omuz, a, b); kapsul(t, omuz, q.dirsek, KAL.kol, renk); kapsul(t, q.dirsek, q.el, KAL.onkol, renk) }
  kolCiz(p.ku, RENK.uzak)
  bacakCiz(p.u, RENK.uzak)
  kapsul(t, kalca, boyun, KAL.govde, RENK.govde)
  kapsul(t, bas, bas, UZ.bas, RENK.govde)
  // göz: yüzün baktığı yönde
  const gx = Math.round(bas[0] + 2), gy = Math.round(bas[1] - 1)
  t.koy(gx, gy, hex(RENK.goz)); t.koy(gx, gy + 1, hex(RENK.goz))
  bacakCiz(p.y, RENK.yakin)
  kolCiz(p.ky, RENK.yakin)
  temizle(t, { dokunma: (c) => c === hex(RENK.goz) })
  return hatDis(t, RENK.hat)
}
export const KUKLA_HAT = RENK.hat

const takas = (p) => ({ ...p, y: p.u, u: p.y, ky: p.ku, ku: p.ky })

// ----- yürüme: 4 poz, sonra öteki bacakla -----
const YURU = [
  { y: [24, 4], u: [-20, 8], ky: [-22, 12], ku: [22, 18], egim: 2 },
  { y: [14, 18], u: [-14, 40], ky: [-14, 12], ku: [14, 18], egim: 2, sek: -1 },
  { y: [2, 6], u: [14, 70], ky: [-2, 12], ku: [2, 18], egim: 2 },
  { y: [-15, 2], u: [27, 34], ky: [12, 14], ku: [-12, 16], egim: 2, sek: 1 },
]
export const yurume = () => [...YURU, ...YURU.map(takas)].map(kukla)
export const YURU_ADLAR = ['temas', 'en alçak', 'geçiş', 'en yüksek', 'temas (öteki bacak)', 'en alçak', 'geçiş', 'en yüksek']

// Kol-bacak: yanlış (aynı taraf kol ve bacak birlikte ileri) / doğru (karşı)
export const kolBacak = () => [kukla({ ...YURU[0], ky: [22, 18], ku: [-22, 12] }), kukla(YURU[0])]

// ----- koşu: 4 poz, sonra öteki bacakla -----
const KOS = [
  { y: [52, 88], u: [-40, 96], ky: [-58, 92], ku: [52, 84], egim: 14, havada: 3 },
  { y: [40, 32], u: [-46, 52], ky: [-42, 80], ku: [42, 76], egim: 14, havada: 1 },
  { y: [28, 8], u: [-34, 82], ky: [-30, 84], ku: [30, 84], egim: 14 },
  { y: [2, 26], u: [30, 100], ky: [-6, 90], ku: [6, 90], egim: 14, sek: -2 },
]
export const KOS_ADLAR = ['sıçrama', 'düşüş', 'temas', 'toparlanma']
export const kosu8 = () => [...KOS, ...KOS.map(takas)].map(kukla)
export const kosu6 = () => [KOS[0], KOS[1], KOS[2], takas(KOS[0]), takas(KOS[1]), takas(KOS[2])].map(kukla)
export const kosu4 = () => [KOS[1], KOS[2], takas(KOS[1]), takas(KOS[2])].map(kukla)
export const turet = () => [kukla(YURU[0]), kukla(KOS[2])]
