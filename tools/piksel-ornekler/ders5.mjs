// Ders 5 örnekleri: zamanlama (zıplayan top), anahtar/ara kare (sarkaç), onion skin, easing.
import { Tuval, hex, cizgi, elips } from './lib.mjs'
import { top, hatIc } from './araclar.mjs'

const TOP = ['#7a2e3b', '#c2503a', '#f08a3c', '#ffd27a']
const TOP_HAT = '#2b1420'
const GOLGE = '#3a3350'
const topCiz = (r = 4) => hatIc(top(2 * r + 3, 2 * r + 3, r + 1.5, r + 1.5, r + 0.55, TOP, { esik: [0.35, 0.62, 0.86], isik: [-0.5, -0.6, 0.62] }), TOP_HAT)

// ----- zamanlama: aynı 4 çizim, tepede uzun bekleyen süre -----
export function zipla() {
  const yer = 31
  return [23, 14, 5, 14].map((y, i) => {
    const t = new Tuval(32, 32)
    const yuk = (23 - y) / 18
    const g = Math.round(5 - yuk * 2.5)
    elips(t, 16, yer - 0.5, g, 1.1, hex(GOLGE))
    t.bas(topCiz(5), 10, y - 6)
    void i
    return t
  })
}

// ----- sarkaç (fener) -----
const IP = '#5a4a6a', CIVI = '#2b2340'
function sarkac(aci, hayalet) {
  const t = new Tuval(32, 32)
  const px = 16, py = 3, L = 18
  const ciz = (a, renkIp, govde) => {
    const r = (a * Math.PI) / 180
    const bx = px + Math.sin(r) * L, by = py + Math.cos(r) * L
    cizgi(t, px, py, bx, by, hex(renkIp))
    t.bas(govde, Math.round(bx) - 5, Math.round(by) - 4)
  }
  if (hayalet !== undefined) ciz(hayalet, '#c9c2de', topCiz(4).esle(() => hex('#c9c2de')))
  ciz(aci, IP, topCiz(4))
  for (const [x, y] of [[15, 2], [16, 2], [15, 3], [16, 3]]) t.koy(x, y, hex(CIVI))
  return t
}
const ACILAR = [-38, 0, 38, 0]
export const anahtarAra = () => ACILAR.map((a) => sarkac(a))
export const onion = () => ACILAR.map((a, i) => sarkac(a, ACILAR[(i + 3) % 4]))

// ----- easing: üstte sabit hız, altta yavaşla-hızlan -----
export function easing() {
  const n = 8, x0 = 5, x1 = 42
  return Array.from({ length: n }, (_, i) => {
    const tri = 1 - Math.abs((2 * i) / n - 1)
    const kolay = (1 - Math.cos(Math.PI * tri)) / 2
    const t = new Tuval(48, 24)
    for (let x = 2; x <= 45; x++) { t.koy(x, 11, hex('#b9b2cf')); t.koy(x, 23, hex('#b9b2cf')) }
    t.bas(topCiz(4), Math.round(x0 + (x1 - x0) * tri) - 5, 0)
    t.bas(topCiz(4).esle((c) => c === hex(TOP_HAT) ? c : hex(['#2a3a6e', '#3f6fc4', '#7fb2f0', '#d2ecff'][TOP.map(hex).indexOf(c)] || '#3f6fc4')), Math.round(x0 + (x1 - x0) * kolay) - 5, 12)
    return t
  })
}
