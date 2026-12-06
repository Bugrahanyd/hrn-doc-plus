// Hata ayıklama: örnek karesini harf ızgarası olarak yaz. node dok.mjs <ad> [kare]
import { ornekler } from './cizimler.mjs'
import { hexYaz } from './lib.mjs'
const o = ornekler.find((x) => x.ad === process.argv[2]); const t = o.kareler[+(process.argv[3] || 0)]
const harf = new Map(); const ab = 'abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789'
let s = '    ' + [...Array(t.w).keys()].map((x) => x % 10).join('') + '\n'
for (let y = 0; y < t.h; y++) { s += String(y).padStart(3) + ' '; for (let x = 0; x < t.w; x++) { const c = t.al(x, y); if (!c) { s += '.'; continue } if (!harf.has(c)) harf.set(c, ab[harf.size]); s += harf.get(c) } s += '\n' }
console.log(s); console.log([...harf].map(([c, h]) => h + '=' + hexYaz(c)).join(' '))
