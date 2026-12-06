// Pixel+ örnek çizimleri için küçük yardımcılar (lib.mjs üstüne).
import { Tuval, hex, izgaraCiz, satirlar, hatCek, temizle } from './lib.mjs'

export const T = (w, h) => new Tuval(w, h)

/** Metin ızgarasından tuval; palet: harf -> '#rrggbb'. */
export const G = (metin, palet, ad) => izgaraCiz(satirlar(metin), palet, undefined, undefined, ad)

/** Tek renk siluet. */
export const siluet = (t, renk) => t.kopya().esle(() => hex(renk))

/** Renk eşleme: { '#kaynak': '#hedef' }. */
export function esle(t, harita) {
  const m = new Map(Object.entries(harita).map(([a, b]) => [hex(a), hex(b)]))
  return t.kopya().esle((c) => m.get(c) ?? c)
}

/** İç dış hat: dış halkadaki pikselleri hat rengine çevirir. fn(x, y, altRenk) verilirse renk seçer. */
export function hatIc(t, renk, fn) {
  const k = t.kopya(), kaynak = t
  return hatCek(k, renk ? hex(renk) : 0, fn ? (x, y) => hex(fn(x, y, kaynak.al(x, y))) : undefined)
}

/** Dış dış hat: şeklin çevresine (4 yön) 1 px hat ekler. */
export function hatDis(t, renk) {
  const k = t.kopya(), c = hex(renk)
  for (let y = 0; y < t.h; y++) for (let x = 0; x < t.w; x++) {
    if (t.al(x, y)) continue
    if (t.al(x - 1, y) || t.al(x + 1, y) || t.al(x, y - 1) || t.al(x, y + 1)) k.koy(x, y, c)
  }
  return k
}

/** Kaydır (saydam doldurur). */
export function kaydir(t, dx, dy) { const k = new Tuval(t.w, t.h); return k.bas(t, dx, dy) }

/** Satır aralığını kaydır: y0..y1 satırlarını dy kadar aşağı (üst üste binerse üstteki kazanır). */
export function satirKaydir(t, y0, y1, dy) {
  const k = t.kopya()
  for (let y = y0; y <= y1; y++) for (let x = 0; x < t.w; x++) k.koy(x, y, 0)
  const parca = new Tuval(t.w, t.h)
  for (let y = y0; y <= y1; y++) for (let x = 0; x < t.w; x++) parca.koy(x, y + dy, t.al(x, y))
  return k.bas(parca)
}

/** Birden çok tuvali yan yana tek kareye diz: [[tuval, x, y], ...]. */
export function diz(w, h, parcalar) { const t = new Tuval(w, h); for (const [p, x, y] of parcalar) t.bas(p, x, y); return t }

/** Renk kutuları: renkler dizisi, kutu boyu, aralık, yön ('yatay'|'dikey'). */
export function kutular(t, renkler, x, y, b, ara = 1, yon = 'yatay') {
  renkler.forEach((r, i) => {
    const ox = yon === 'yatay' ? x + i * (b + ara) : x, oy = yon === 'yatay' ? y : y + i * (b + ara)
    for (let j = 0; j < b; j++) for (let k = 0; k < b; k++) t.koy(ox + k, oy + j, hex(r))
  })
  return t
}

/** Tuvali yatay çevir. */
export function cevir(t) { const k = new Tuval(t.w, t.h); for (let y = 0; y < t.h; y++) for (let x = 0; x < t.w; x++) k.koy(t.w - 1 - x, y, t.al(x, y)); return k }

export { temizle, hex }

/**
 * Parça dili: her satır 'y: x0-x1 harf, x2 harf, ...'. Örn. '5: 10-15h 16k'.
 * Sonra gelen parça öncekinin üstüne yazar. Palet: harf -> '#rrggbb'.
 */
export function P(w, h, metin, palet) {
  const t = new Tuval(w, h)
  for (const sat of metin.split('\n').map((s) => s.trim()).filter(Boolean)) {
    if (sat.startsWith('//')) continue
    const [ys, govde] = sat.split(':')
    const [ya, yb] = ys.split('-').map(Number)
    for (const p of govde.trim().split(/\s+/)) {
      const m = p.match(/^(\d+)(?:-(\d+))?([A-Za-z])$/)
      if (!m) throw new Error('Parça okunamadı: ' + p + ' (' + sat + ')')
      const x0 = +m[1], x1 = m[2] ? +m[2] : x0, c = palet[m[3]]
      if (!c) throw new Error('Palette yok: ' + m[3])
      for (let y = ya; y <= (yb ?? ya); y++) for (let x = x0; x <= x1; x++) t.koy(x, y, c === '.' ? 0 : hex(c))
    }
  }
  return t
}

import { ciftHat, yetimler } from './lib.mjs'
/**
 * Dış hatta L köşe bırakan pikselleri tabandan siler (köşe yuvarlama). Hat iç halkaya çekileceği için
 * önce tabanda düzeltilir; böylece siluet, renk ve hat adımları aynı biçimde kalır.
 * koru(x, y): silinmeyecek pikseller.
 */
export function kosesiz(t, hatRenk = '#000000', { koru, tur = 20 } = {}) {
  const h = hex(hatRenk)
  const say = (k) => { const s = hatCek(k.kopya(), h); const c = ciftHat(s, new Set([h])); return { L: c.L, n: c.L.length * 3 + c.blok.length * 10 + yetimler(s).yetim.length * 5 } }
  let k = t.kopya()
  for (let i = 0; i < tur; i++) {
    const s = say(k)
    if (!s.L.length) break
    let iyi = false
    for (const [x, y] of s.L) {
      if (koru && koru(x, y)) continue
      const d = k.kopya(); d.koy(x, y, 0)
      if (say(d).n < s.n) { k = d; iyi = true; break }
    }
    if (!iyi) break
  }
  return k
}

/** HSV (derece, 0-100, 0-100) -> '#rrggbb'. */
export function hsv(h, s, v) {
  h = ((h % 360) + 360) % 360; s /= 100; v /= 100
  const f = (n) => { const k = (n + h / 60) % 6; return v - v * s * Math.max(0, Math.min(k, 4 - k, 1)) }
  return '#' + [f(5), f(3), f(1)].map((x) => Math.round(x * 255).toString(16).padStart(2, '0')).join('')
}
/** İki rengi karıştır (t: 0 = a, 1 = b). */
export function karistir(a, b, t) {
  const pa = [1, 3, 5].map((i) => parseInt(a.slice(i, i + 2), 16)), pb = [1, 3, 5].map((i) => parseInt(b.slice(i, i + 2), 16))
  return '#' + pa.map((v, i) => Math.round(v + (pb[i] - v) * t).toString(16).padStart(2, '0')).join('')
}

import { kure } from './lib.mjs'
/** Gölgeli top: rampa koyudan açığa. Yetim pikseller temizlenir. */
export function top(w, h, cx, cy, r, rampa, { isik, esik, ry } = {}) {
  const t = new Tuval(w, h)
  kure(t, cx, cy, r, ry ?? r, rampa, { isik, esik })
  return temizle(t)
}
