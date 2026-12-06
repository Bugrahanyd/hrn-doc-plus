// Ayla: rehber-3 özgün örnek karakteri. 48x48 karede ~34 px boy; bordo kapüşonlu pelerin, elinde fener.
// Katmanlar: pelerin (arkada, rüzgârda; animasyonda bir kare geriden gelir), alt (etek ve çizmeler, sabit),
// ust (kapüşon, yüz, omuzlar, kol, fener; nefeste 1 px iner).
import { P, siluet, hatIc, kosesiz, T } from './araclar.mjs'
import { hex } from './lib.mjs'

// Rampalar koyudan açığa; koyulaştıkça mora, açıldıkça turuncuya kayar (ton kaydırma).
export const RAMPA = {
  pelerin: ['#2a1030', '#4f1a3e', '#7a2748', '#a8445a'],
  ten: ['#c7866a', '#f0c29a'],
  tunik: ['#2c3d5a', '#3e5a7a'],
  metal: ['#7a4a1f', '#c58a2e'],
  isik: ['#ffd35a', '#fff2b0'],
}
export const A_HAT = '#1b0f1f'
const [D, C, c, l] = RAMPA.pelerin
const R = {
  D, C, c, l, k: RAMPA.ten[1], K: RAMPA.ten[0], t: RAMPA.tunik[1], T: RAMPA.tunik[0],
  m: RAMPA.metal[1], M: RAMPA.metal[0], g: RAMPA.isik[0], G: RAMPA.isik[1], e: A_HAT, s: D, b: RAMPA.metal[0], a: RAMPA.ten[0],
}
// Düz renk: her bölge tek taban rengi.
const DZ = { ...R, D: c, C: c, l: c, K: R.k, T: R.t, M: R.m, G: R.g }
// Saç, iç gölge ve çizme düz adımda da koyu kalır (kendi taban renkleri bu).
DZ.s = D; DZ.i = D; DZ.b = R.b
R.i = D

const UST_TABAN = `
10: 17-18c
11: 17-20c
12: 17-23c
13: 17-27c
14: 16-29c
15: 16-30c
16-21: 16-31c
22: 15-32c
14: 21-26i
15: 19-28i
16-21: 18-29i
22: 20-27i
15: 21-26s
16: 19-28s
17: 19-28s 23-27k
18: 19-21s 22-27k 28s
19-21: 19s 20-27k 28s
19-20: 22e 25e
21: 23-24a
22: 22-25k
23: 14-33c
24: 13-34c 23-24t
25: 13-35c 22-25t
26: 12-35c 22-25t
27: 12-36c 21-26t
28-29: 12-37c 21-26t
23: 23-24m
30: 30-36c
29-31: 37-38k
30: 21-26M 23-24m
32: 39m
33: 37-41m
34-38: 37m 38-40g 41m
39: 37-41m
40: 38-40m
`
const UST_GOLGE = `
10: 17-18l
11: 17-19l
12: 17-20l
13: 17-21l 25-27C
14: 16-18l 27-29C
15: 16-17l 28-30C
16-18: 16l
16-21: 29-31C
22: 29-32C
16: 20-22C
17: 26-27K
18-21: 27K
22: 25K
23: 14-17l 28-33C
24: 13-15l 29-34C 33D
25-26: 13-14l 30-35C 34D
27: 30-36C
28: 30-37C
29-30: 30-36C
24-29: 25-26T
34-38: 41M 37M
35-37: 39G
36: 38-40G
33: 39-41M
39: 38-41M
40: 40M
`
const ALT_TABAN = `
30-33: 12-35c 21-26t
34-37: 11-35c 20-27t
38-39: 10-35c 20-27t
40: 11-34c
41-43: 18-22b 25-29b
44: 19-22b 25-28b
`
const ALT_GOLGE = `
31-33: 25-26T
34-39: 26-27T
30-40: 30-35C
33-40: 33D
30-32: 33-35D
31-40: 15C 18C
38-40: 10-13C
40: 19-28C
41-44: 21-22D 28-29D
`
// Pelerinin rüzgârda arkaya (sola) savrulan ucu (astar rengi).
const PELERIN = `
26-29: 10-12i
30-33: 8-12i
34-37: 7-11i
38-40: 6-10i
41: 7-9i
`
const PELERIN_GOLGE = `
30-41: 9C
`

const ciz = (metin, golge) => P(48, 48, metin, golge ? R : DZ)
function bilesik(golge, dyUst = 0, dyPelerin = 0) {
  const t = T(48, 48)
  t.bas(ciz(PELERIN + (golge ? PELERIN_GOLGE : ''), golge), 0, dyPelerin)
  t.bas(ciz(ALT_TABAN + (golge ? ALT_GOLGE : ''), golge))
  t.bas(ciz(UST_TABAN + (golge ? UST_GOLGE : ''), golge), 0, dyUst)
  return t
}

// Seçici dış hat: her bölgenin hattı kendi rampasının en koyusu; ışık alan (sol-üst) kenarda bir ton açık.
const HAT_HARITA = new Map()
const rampaHat = (rampa, koyu, acik) => rampa.forEach((r) => HAT_HARITA.set(hex(r), [koyu, acik]))
rampaHat(RAMPA.pelerin, A_HAT, C)
rampaHat(RAMPA.ten, A_HAT, RAMPA.ten[0])
rampaHat(RAMPA.tunik, A_HAT, RAMPA.tunik[0])
rampaHat(RAMPA.metal, A_HAT, RAMPA.metal[0])
rampaHat(RAMPA.isik, RAMPA.metal[0], RAMPA.metal[1])
export function seciciHat(t) {
  const h = hatIc(t, null, (x, y, alt) => {
    const [koyu, acik] = HAT_HARITA.get(alt) || [A_HAT, A_HAT]
    const isikli = !t.al(x - 1, y) || !t.al(x, y - 1)
    const golgeli = !t.al(x + 1, y) || !t.al(x, y + 1)
    return isikli && !golgeli ? acik : koyu
  })
  return halkaTemizle(h, t)
}
// Halkada tek kalan (8 komşusunda eşi olmayan) hat pikselini, bölgesinin öteki hat rengine çevirir.
function halkaTemizle(h, alt) {
  const k = h.kopya()
  for (let y = 0; y < h.h; y++) for (let x = 0; x < h.w; x++) {
    const a = alt.al(x, y), c = h.al(x, y)
    if (!a || c === a) continue
    const es = (v) => [[-1, 0], [1, 0], [0, -1], [0, 1], [-1, -1], [1, -1], [-1, 1], [1, 1]].some(([dx, dy]) => k.al(x + dx, y + dy) === v)
    if (es(c)) continue
    const [koyu, acik] = (HAT_HARITA.get(a) || [A_HAT, A_HAT]).map(hex)
    const diger = c === koyu ? acik : koyu
    if (es(diger)) k.koy(x, y, diger)
  }
  return k
}

function maskele(t, m) { for (let i = 0; i < t.p.length; i++) if (!m.p[i]) t.p[i] = 0; return t }
const MASKE = new Map()
function kare(golge, dyUst = 0, dyPelerin = 0) {
  const k = dyUst + ',' + dyPelerin
  if (!MASKE.has(k)) MASKE.set(k, kosesiz(bilesik(false, dyUst, dyPelerin), A_HAT))
  return maskele(bilesik(golge, dyUst, dyPelerin), MASKE.get(k))
}
export const aylaDuz = () => kare(false)
export const aylaGolge = () => kare(true)
export const aylaHat = (dyUst = 0, dyPelerin = 0) => seciciHat(kare(true, dyUst, dyPelerin))
export const aylaSiluet = () => siluet(aylaDuz(), '#3a3350')
export const aylaIdle = () => [[0, 0], [1, 0], [1, 1], [0, 1]].map(([u, p]) => aylaHat(u, p))

import { kutular } from './araclar.mjs'
/** Rampalı palet görseli: her satır bir rampa, koyudan açığa; en altta hat rengi. */
export function aylaPalet() {
  const t = T(48, 48)
  ;[RAMPA.pelerin, RAMPA.ten, RAMPA.tunik, RAMPA.metal, RAMPA.isik, [A_HAT]].forEach((g, i) => kutular(t, g, 4, 3 + i * 7, 6, 1))
  return t
}
