// Poyraz: rehber-2 özgün örnek karakteri. 32x32, sağa yatık sivri turuncu saç, mavi ceket, rüzgârda kırmızı atkı.
import { P, siluet, hatIc } from './araclar.mjs'

const R = {
  o: '#2b1d2f', h: '#e07b2e', H: '#9e4a24', k: '#f6cfa4', K: '#d8936e',
  c: '#3f83d8', C: '#284c94', r: '#d9433b', R: '#93283a', p: '#284c94', P: '#1d2a5a', b: '#9e4a24', e: '#2b1d2f', m: '#d8936e', z: '#284c94',
}
// Düz renk paleti: gölge harfleri taban rengine döner.
const D = { ...R, H: R.h, K: R.k, C: R.c, R: R.r, P: R.p }
export const POYRAZ_PALET = [R.o, R.H, R.h, R.K, R.k, R.P, R.C, R.c, R.R, R.r]
export const P_HAT = R.o
export const P_SILUET = '#3a3350'

const TABAN = `
1: 10h 16h
2: 9-11h 15-17h 21h
3: 8-11h 14-17h 20-22h
4: 8-23h
5: 7-24h
6: 6-25h
7-8: 7-24h
9: 7-10h 11-13k 14-16h 17-20k 21-24h
10: 7-9h 10-22k 15h 23-24h
11: 8-9h 10-22k 23-24h
12: 8-9h 10-22k 23h 13e 19e
13: 9h 10-22k 23h 13e 19e
14: 10-22k
15: 10-22k 15-17m
16: 11-21k
17: 10-22r
18: 10-25r
19: 11-22c 23-28r
20: 9-23c 24-29r
21-24: 8-24c
21: 26-29r
25: 8-10k 11-21c 22-24k
26: 9-10k 11-21c 22-23k
27: 11-21p
28: 11-15p 17-21p
29: 10-15b 17-22b
30: 11-15b 17-21b`

const GOLGE = `
2: 11H 17H
3: 11H 17H 21-22H
4: 20-23H
5: 21-24H
6: 21-25H
7: 21-24H
8: 22-24H
9: 11-13K 17-20K 21-24H
10: 10K 14K 16K 21-22K 23-24H
11: 21-22K 23-24H
12-13: 21-22K 23H
14-15: 21-22K
16: 18-21K
17: 20-22R
18: 19-25R
19: 11-22C
20-26: 11C 21C
21-24: 18-20C 23-24C
25-26: 18-20C
27: 14-16P 17-21P
28: 14-15P 20-21P
20-26: 16z
`

import { kosesiz } from './araclar.mjs'
// Önce taban biçim köşeleri yuvarlanır, sonra aynı maske her adıma uygulanır.
const MASKE = kosesiz(P(32, 32, TABAN, D), R.o)
const ciz = (golge = true) => { const t = P(32, 32, TABAN + (golge ? GOLGE : ''), golge ? R : D); for (let i = 0; i < t.p.length; i++) if (!MASKE.p[i]) t.p[i] = 0; return t }
export const poyrazDuz = () => ciz(false)
export const poyrazGolge = () => ciz(true)
export const poyrazHat = () => hatIc(poyrazGolge(), P_HAT)
import { satirKaydir } from './araclar.mjs'
/** Nefes: baş ve gövde (0-25. satırlar) 1 px aşağı, bacaklar yerinde. */
export const poyrazNefes = () => hatIc(kosesiz(satirKaydir(poyrazGolge(), 0, 25, 1), R.o), P_HAT)
export const poyrazSiluet = () => siluet(poyrazDuz(), P_SILUET)

// Tanınma öğesi olmadan: yuvarlak saç, savrulan atkı ucu yok (Ders 4 karşılaştırması için).
const SADE = TABAN
  .replace(/^1: .*$/m, '').replace(/^2: .*$/m, '').replace(/^3: .*$/m, '')
  .replace('4: 8-22h', '4: 11-21h').replace('5: 6-23h', '5: 9-23h').replace('6: 7-25h', '6: 8-24h')
  .replace('18: 10-25r', '18: 10-22r').replace('19: 11-22c 23-28r', '19: 11-22c').replace('20: 9-23c 24-29r', '20: 9-23c').replace('21: 26-29r', '')
export const poyrazSadeSiluet = () => siluet(kosesiz(P(32, 32, SADE, D), R.o), P_SILUET)

import { kutular, T } from './araclar.mjs'
/** Palet görseli: her satır bir bölgenin renkleri, koyudan açığa (hat, saç, ten, ceket+pantolon, atkı). */
export function poyrazPalet() {
  const t = T(32, 32)
  ;[[R.o], [R.H, R.h], [R.K, R.k], [R.P, R.C, R.c], [R.R, R.r]].forEach((g, i) => kutular(t, g, 3, 2 + i * 6, 5, 1))
  return t
}
