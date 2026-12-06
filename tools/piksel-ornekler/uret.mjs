// HRN DOC+ Pixel+ içerik üreticisi. Çalıştır: node tools/piksel-ornekler/uret.mjs [--onizleme <klasör>]
// Çizimler cizimler.mjs'de (metin ızgarası + küçük çizim kodu), ders/rehber metinleri icerik.mjs'de.
// Çıktı: app/src/main/assets/pixel/ornekler/<ad>.png+json, pixel/dersler/ders-XX.json, pixel/rehber/rehber-N.json.
// Her çizim denetlenir (yetim piksel, renk sayısı, boyut, çift hat, kapalı boş alan); uyarılar sonda yazılır.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { Tuval, png, hex, hexYaz, yetimler, bosAlanlar, ciftHat, bbox } from './lib.mjs'
import { ornekler } from './cizimler.mjs'
import { dersler, rehberler } from './icerik.mjs'

const KOK = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const PIXEL = path.join(KOK, 'app/src/main/assets/pixel')
const uyarilar = []
const uyar = (s) => uyarilar.push(s)

function sayfa(o) {
  const n = o.kareler.length
  const t = new Tuval(o.w * n, o.h)
  o.kareler.forEach((k, i) => t.bas(k, i * o.w, 0))
  return t
}

function denetle(o) {
  const n = o.kareler.length
  if (o.kareAdlari && o.kareAdlari.length !== n) uyar(`${o.ad}: kareAdlari ${o.kareAdlari.length} ad, ${n} kare`)
  if (!/^[a-z0-9]+(-[a-z0-9]+)*$/.test(o.ad)) uyar(`${o.ad}: ad küçük harf-tire değil`)
  o.kareler.forEach((k, i) => { if (k.w !== o.w || k.h !== o.h) uyar(`${o.ad}: kare ${i} boyutu ${k.w}x${k.h}, beklenen ${o.w}x${o.h}`) })
  if (o.sureMs.length !== n) uyar(`${o.ad}: sureMs ${o.sureMs.length} değer, ${n} kare`)
  if (o.w * n > 4096) uyar(`${o.ad}: sayfa 4096 px'ten geniş`)
  const tum = new Set(); o.kareler.forEach((k) => k.renkler().forEach((c) => tum.add(c)))
  if (o.enFazlaRenk && tum.size > o.enFazlaRenk) uyar(`${o.ad}: ${tum.size} renk, sınır ${o.enFazlaRenk}`)
  const kasitli = new Set((o.kasitli || []).map(([k, x, y]) => `${k},${x},${y}`))
  const haric = (k, x, y) => (o.haric || []).some(([kk, x0, y0, x1, y1]) => (kk === -1 || kk === k) && x >= x0 && x <= x1 && y >= y0 && y <= y1)
  let capraz = 0
  o.kareler.forEach((k, i) => {
    const y = yetimler(k)
    capraz += y.capraz.length
    const gercek = y.yetim.filter(([x, yy]) => !kasitli.has(`${i},${x},${yy}`) && !kasitli.has(`-1,${x},${yy}`) && !haric(i, x, yy))
    if (gercek.length) uyar(`${o.ad}: kare ${i} yetim piksel ${gercek.length}: ${gercek.slice(0, 8).map((p) => p.join(',')).join(' ')}`)
    if (!o.bosAlanSerbest) {
      const b = bosAlanlar(k).filter(([x, yy]) => !haric(i, x, yy))
      if (b.length) uyar(`${o.ad}: kare ${i} kapalı boş alan ${b.length} px: ${b.slice(0, 6).map((p) => p.join(',')).join(' ')}`)
    }
    if (o.hatRenk) {
      const c = ciftHat(k, new Set(o.hatRenk.map(hex)))
      const blok = c.blok.filter(([x, yy]) => !haric(i, x, yy)), L = c.L.filter(([x, yy]) => !haric(i, x, yy))
      if (blok.length) uyar(`${o.ad}: kare ${i} hatta 2x2 blok: ${blok.slice(0, 6).map((p) => p.join(',')).join(' ')}`)
      if (L.length) uyar(`${o.ad}: kare ${i} hatta L köşe: ${L.slice(0, 8).map((p) => p.join(',')).join(' ')}`)
    }
    if (o.kenarDenetimi) {
      const b = bbox(k)
      if (b.x0 < 1 || b.y0 < 1 || b.x1 > o.w - 2 || b.y1 > o.h - 2) uyar(`${o.ad}: kare ${i} kenara değiyor (1 px boşluk yok)`)
      if (o.pivot && b.y1 !== o.pivot[1]) uyar(`${o.ad}: kare ${i} en alt piksel ${b.y1}, pivot y ${o.pivot[1]}`)
    }
  })
  for (let i = 1; i < n; i++) if (o.kareler[i].esit(o.kareler[i - 1])) uyar(`${o.ad}: kare ${i - 1} ve ${i} aynı`)
  return { renk: tum.size, capraz }
}

function meta(o) {
  const n = o.kareler.length
  return {
    ad: o.ad, tur: o.tur || 'karakter', kareGenislik: o.w, kareYukseklik: o.h, duzen: 'satir',
    pivot: o.pivot || [Math.floor(o.w / 2), o.h - 1],
    animasyonlar: o.animasyonlar || [{ ad: o.animAd || (n > 1 ? 'bekle' : 'kare'), ilk: 0, son: n - 1, sureMs: o.sureMs, dongu: o.dongu ?? true }],
    ...(o.kareAdlari ? { kareAdlari: o.kareAdlari } : {}),
    palet: 'ornek', surum: 1,
  }
}

function yazJson(dosya, veri) {
  fs.mkdirSync(path.dirname(dosya), { recursive: true })
  fs.writeFileSync(dosya, JSON.stringify(veri, null, 2) + '\n')
}

// ----- örnekler -----
const adlar = new Set()
const ozet = []
for (const o of ornekler) {
  if (adlar.has(o.ad)) uyar(`${o.ad}: ad iki kez kullanılmış`)
  adlar.add(o.ad)
  const d = denetle(o)
  const dir = path.join(PIXEL, 'ornekler')
  fs.mkdirSync(dir, { recursive: true })
  fs.writeFileSync(path.join(dir, o.ad + '.png'), png(sayfa(o)))
  yazJson(path.join(dir, o.ad + '.json'), meta(o))
  ozet.push(`${o.ad.padEnd(26)} ${String(o.w).padStart(2)}x${String(o.h).padEnd(2)} ${o.kareler.length} kare  ${String(d.renk).padStart(2)} renk${d.capraz ? `  (çapraz bağlı ${d.capraz})` : ''}`)
}
// Eski örnekleri temizle
for (const f of fs.readdirSync(path.join(PIXEL, 'ornekler'))) {
  const ad = f.replace(/\.(png|json)$/, '')
  if (!adlar.has(ad)) fs.rmSync(path.join(PIXEL, 'ornekler', f))
}

// ----- dersler ve rehberler -----
const KONTROL = new Set(['enFazlaRenk', 'enAzRenk', 'tekRenk', 'boy', 'yetim', 'ciftHat', 'bosAlan', 'kareSayisi', 'sureMs', 'farkliKareler', 'paletRenk', 'halkaEnAzRenk'])
function kontrolDenetle(yer, k) {
  if (!k) return
  for (const a of Object.keys(k)) if (!KONTROL.has(a)) uyar(`${yer}: bilinmeyen kontrol alanı ${a}`)
  for (const a of ['yetim', 'bosAlan']) if (k[a] && !['hata', 'uyari', 'yok'].includes(k[a])) uyar(`${yer}: ${a} değeri ${k[a]}`)
  for (const a of ['enFazlaRenk', 'enAzRenk', 'halkaEnAzRenk']) if (k[a] !== undefined && !(Number.isInteger(k[a]) && k[a] > 0)) uyar(`${yer}: ${a} pozitif tam sayı olmalı`)
  for (const a of ['boy', 'sureMs', 'paletRenk', 'kareSayisi']) if (k[a] && !(Array.isArray(k[a]) && k[a].length === 2 && k[a][0] <= k[a][1])) uyar(`${yer}: ${a} [en az, en çok] olmalı`)
}
function soruDenetle(yer, s) {
  if (!s) { uyar(`${yer}: soru yok`); return }
  if (s.secenekler?.length !== 3) uyar(`${yer}: 3 seçenek değil`)
  if (!(s.dogru >= 0 && s.dogru < s.secenekler.length)) uyar(`${yer}: doğru indeksi geçersiz`)
  if (!s.aciklama) uyar(`${yer}: açıklama yok`)
}
const ornekVar = (ad, yer) => { if (!adlar.has(ad)) uyar(`${yer}: örnek '${ad}' yok`) }

for (const d of dersler) {
  if (d.kartlar.length < 4 || d.kartlar.length > 6) uyar(`${d.id}: ${d.kartlar.length} kart`)
  d.kartlar.forEach((k, i) => {
    const yer = `${d.id} kart ${i + 1}`
    ornekVar(k.ornek, yer)
    if (!Array.isArray(k.metin) || k.metin.length < 1 || k.metin.length > 3) uyar(`${yer}: metin 1-3 cümle olmalı`)
    soruDenetle(yer, k.soru)
  })
  soruDenetle(`${d.id} prova`, d.prova)
  kontrolDenetle(`${d.id} ödev`, d.odev.kontrol)
  yazJson(path.join(PIXEL, 'dersler', d.id + '.json'), d)
}
// Örnek, kendi adımının kontrolünden geçiyor mu? (uygulamadaki Kontrol et'in kabaca aynısı)
function ornekKontrol(yer, ad, k) {
  const o = ornekler.find((x) => x.ad === ad)
  if (!o || !k) return
  const tum = new Set(); o.kareler.forEach((t) => t.renkler().forEach((c) => tum.add(c)))
  if (k.enFazlaRenk && tum.size > k.enFazlaRenk) uyar(`${yer}: örnekte ${tum.size} renk, kontrol sınırı ${k.enFazlaRenk}`)
  if (k.enAzRenk && tum.size < k.enAzRenk) uyar(`${yer}: örnekte ${tum.size} renk, kontrol en az ${k.enAzRenk}`)
  if (k.paletRenk && (tum.size < k.paletRenk[0] || tum.size > k.paletRenk[1])) uyar(`${yer}: palet örneğinde ${tum.size} renk, kontrol ${k.paletRenk.join('-')}`)
  if (k.tekRenk && tum.size !== 1) uyar(`${yer}: siluet örneği tek renk değil`)
  if (k.kareSayisi && (o.kareler.length < k.kareSayisi[0] || o.kareler.length > k.kareSayisi[1])) uyar(`${yer}: örnek ${o.kareler.length} kare`)
  if (k.sureMs && o.sureMs.some((m) => m < k.sureMs[0] || m > k.sureMs[1])) uyar(`${yer}: örnek süreleri ${k.sureMs.join('-')} dışında`)
  o.kareler.forEach((t, i) => {
    if (k.boy) { const b = bbox(t); if (b.h < k.boy[0] || b.h > k.boy[1]) uyar(`${yer}: örnek kare ${i} boyu ${b.h}, kontrol ${k.boy.join('-')}`) }
    if (k.halkaEnAzRenk) {
      const h = new Set()
      for (let y = 0; y < t.h; y++) for (let x = 0; x < t.w; x++) if (t.al(x, y) && (!t.al(x - 1, y) || !t.al(x + 1, y) || !t.al(x, y - 1) || !t.al(x, y + 1))) h.add(t.al(x, y))
      if (h.size < k.halkaEnAzRenk) uyar(`${yer}: örnek kare ${i} dış halkada ${h.size} renk, kontrol en az ${k.halkaEnAzRenk}`)
    }
  })
}
for (const r of rehberler) {
  r.adimlar.forEach((a) => { ornekVar(a.ornek, `${r.id}/${a.id}`); kontrolDenetle(`${r.id}/${a.id}`, a.kontrol); ornekKontrol(`${r.id}/${a.id}`, a.ornek, a.kontrol) })
  const ilk = ornekler.find((o) => o.ad === r.adimlar[0].ornek)
  if (ilk && (ilk.w !== r.genislik || ilk.h !== r.yukseklik)) uyar(`${r.id}: örnek boyutu ${ilk.w}x${ilk.h}, rehber ${r.genislik}x${r.yukseklik}`)
  yazJson(path.join(PIXEL, 'rehber', r.id + '.json'), r)
}

// ----- önizleme (büyütülmüş, damalı zemin) -----
const oi = process.argv.indexOf('--onizleme')
if (oi > 0) {
  const dir = process.argv[oi + 1]
  fs.mkdirSync(dir, { recursive: true })
  const secim = process.argv[oi + 2]
  for (const o of ornekler) {
    if (secim && !o.ad.startsWith(secim)) continue
    const kat = o.w <= 16 ? 12 : o.w <= 32 ? 8 : o.w <= 48 ? 6 : 4
    const s = sayfa(o)
    const ara = 1
    const W = (o.w + ara) * o.kareler.length - ara
    const b = new Tuval(W * kat, o.h * kat)
    for (let y = 0; y < b.h; y++) for (let x = 0; x < b.w; x++) {
      const kx = Math.floor(x / kat), ky = Math.floor(y / kat)
      const kare = Math.floor(kx / (o.w + ara)), ix = kx % (o.w + ara)
      if (ix >= o.w) { b.koy(x, y, hex('#ff00ff')); continue }
      const c = s.al(kare * o.w + ix, ky)
      const dama = ((kx + ky) & 1) ? '#d8d8d8' : '#c4c4c4'
      b.koy(x, y, c || hex(dama))
    }
    fs.writeFileSync(path.join(dir, o.ad + '.png'), png(b))
  }
}

console.log(ozet.join('\n'))
console.log(`\n${ornekler.length} örnek, ${dersler.length} ders, ${rehberler.length} rehber yazıldı.`)
if (uyarilar.length) { console.log(`\nUYARI (${uyarilar.length}):`); uyarilar.forEach((u) => console.log(' - ' + u)) } else console.log('Uyarı yok.')
void hexYaz
