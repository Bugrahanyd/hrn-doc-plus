// Hata ayıklama: önekle eşleşen örnekleri alt alta tek PNG'de göster. node pano.mjs <önek> <çıktı.png> [kat]
import fs from 'node:fs'
import { ornekler } from './cizimler.mjs'
import { Tuval, png, hex } from './lib.mjs'

const [onek, cikti, katS] = process.argv.slice(2)
const secim = ornekler.filter((o) => o.ad.startsWith(onek))
const kat = +(katS || 6)
const satirlar = secim.map((o) => ({ o, W: (o.w + 1) * o.kareler.length - 1, H: o.h }))
const W = Math.max(...satirlar.map((s) => s.W)) * kat, H = satirlar.reduce((a, s) => a + s.H * kat + 6, 0)
const b = new Tuval(W, H)
let oy = 0
for (const { o, H: h } of satirlar) {
  for (let y = 0; y < h * kat; y++) for (let x = 0; x < W; x++) {
    const kx = Math.floor(x / kat), ky = Math.floor(y / kat)
    const kare = Math.floor(kx / (o.w + 1)), ix = kx % (o.w + 1)
    if (kare >= o.kareler.length) { b.koy(x, oy + y, hex('#202020')); continue }
    if (ix >= o.w) { b.koy(x, oy + y, hex('#ff00ff')); continue }
    const c = o.kareler[kare].al(ix, ky)
    b.koy(x, oy + y, c || hex(((kx + ky) & 1) ? '#d8d8d8' : '#c4c4c4'))
  }
  for (let y = 0; y < 6; y++) for (let x = 0; x < W; x++) b.koy(x, oy + h * kat + y, hex('#202020'))
  oy += h * kat + 6
}
fs.writeFileSync(cikti, png(b))
console.log(secim.map((o) => o.ad).join('\n'))
