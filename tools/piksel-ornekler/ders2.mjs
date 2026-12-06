// Ders 2 örnekleri: rampa, ton kaydırma, doygunluk, parlak+doygun, sıcak-soğuk. Hepsi 32x16: solda rampa şeridi, sağda top.
import { Tuval, hex } from './lib.mjs'
import { hsv, karistir, top, kutular } from './araclar.mjs'

// Rampa: [ton, doygunluk, parlaklık] adımları (koyudan açığa).
const R = (adimlar) => adimlar.map(([h, s, v]) => hsv(h, s, v))

// Sıcak (turuncu) rampa, ton kaydırmalı: koyuya doğru mora, açığa doğru sarıya döner; ortası en doygun.
export const SICAK = R([[330, 55, 28], [355, 68, 50], [18, 80, 76], [34, 66, 93], [48, 40, 100]])
// Aynı turuncu, yalnız siyah/beyaz katılarak: ton hiç dönmüyor.
const TABAN = hsv(18, 80, 76)
export const DUZ = [karistir(TABAN, '#000000', 0.68), karistir(TABAN, '#000000', 0.38), TABAN, karistir(TABAN, '#ffffff', 0.3), karistir(TABAN, '#ffffff', 0.6)]
// Uçları en doygun (yanlış): koyu ve açık uçlar bağırıyor, orta soluk.
export const UC_DOYGUN = R([[340, 100, 30], [0, 85, 52], [18, 45, 72], [34, 85, 92], [48, 100, 100]])
// Hem çok parlak hem çok doygun (yanlış): neon yeşil.
export const NEON = R([[150, 100, 45], [140, 100, 70], [130, 100, 100], [110, 100, 100], [90, 100, 100]])
// Dengeli yeşil: parlak uçta doygunluk düşüyor.
export const YESIL = R([[200, 60, 26], [175, 62, 45], [145, 60, 64], [115, 50, 80], [80, 35, 94]])
// Soğuk (mavi-mor) ve nötr rampalar.
export const SOGUK = R([[262, 60, 24], [248, 62, 44], [228, 62, 68], [205, 50, 86], [185, 28, 98]])
export const NOTR = R([[260, 18, 22], [250, 12, 40], [240, 8, 58], [225, 6, 76], [210, 4, 92]])

const ESIK = [0.38, 0.58, 0.76, 0.9]
const ISIK = [-0.5, -0.6, 0.62]

/** Solda dikey rampa şeridi (5 kutu, 4x2), sağda top. */
export function rampaTop(rampa, { topRampa, serit = true } = {}) {
  const t = new Tuval(32, 16)
  if (serit) [...rampa].reverse().forEach((r, i) => { for (let y = 0; y < 2; y++) for (let x = 0; x < 5; x++) t.koy(2 + x, 1 + i * 3 + y, hex(r)) })
  if (topRampa) {
    const k = top(16, 16, 8, 8, 7.3, topRampa.length === 1 ? topRampa : topRampa, { esik: topRampa.length === 1 ? [] : ESIK, isik: ISIK })
    t.bas(k, 14, 0)
  }
  return t
}
export const rampaAdim = () => [rampaTop(SICAK), rampaTop(SICAK, { topRampa: [SICAK[2]] }), rampaTop(SICAK, { topRampa: SICAK })]
export const tonKaydirma = () => [rampaTop(DUZ, { topRampa: DUZ }), rampaTop(SICAK, { topRampa: SICAK })]
export const doygunluk = () => [rampaTop(UC_DOYGUN, { topRampa: UC_DOYGUN }), rampaTop(SICAK, { topRampa: SICAK })]
export const parlakDoygun = () => [rampaTop(NEON, { topRampa: NEON }), rampaTop(YESIL, { topRampa: YESIL })]

/** İki top yan yana (şerit yok). */
export function ikiTop(a, b) {
  const t = new Tuval(32, 16)
  t.bas(top(16, 16, 8, 8, 7.3, a, { esik: ESIK, isik: ISIK }), 0, 0)
  t.bas(top(16, 16, 8, 8, 7.3, b, { esik: ESIK, isik: ISIK }), 16, 0)
  return t
}
export const sicakSoguk = () => [ikiTop(NOTR, NOTR), ikiTop(SICAK, SOGUK)]
void kutular
