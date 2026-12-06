// Fıstık: rehber-1 özgün örnek karakteri. 16x16, 4 renk (nane yeşili gövde, filiz, hardal ayak, lacivert hat).
import { G, siluet, hatIc } from './araclar.mjs'

export const FP = { m: '#8fe3c6', t: '#3c9e8e', s: '#3c9e8e', a: '#f0b445', n: '#24304c' }
export const F_HAT = '#24304c'
export const F_SILUET = '#3d3a5c'

const govde = (gozler, agiz = '.mmmmmmnnmmmttm.', agiz2 = '.mmmmmmmmmmtttm.') => `
.........ss.....
........ssss....
.......ssss.....
........s.......
.....mmmmmm.....
...mmmmmmmmmm...
..mmmmmmmmmmmm..
.mmmmmmmmmmmmmm.
${gozler[0]}
${gozler[1]}
${agiz}
${agiz2}
..mmmmmttttttm..
..aaaattttaaaa..
.aaaaaattaaaaaa.
..aaaa....aaaa..`

export const GOZ = {
  acik: ['.mmmmnmmmmnmmtm.', '.mmmmnmmmmnmttm.'],
  kapali: ['.mmmmmmmmmmmmtm.', '.mmmnnmmmnnmttm.'],
  mutlu: ['.mmmmnmmmmnmmtm.', '.mmmnmnmmnmnttm.'],
  kizgin: ['.mmmnnmmmmnnmtm.', '.mmmmnmmmmnmttm.'],
}
export const AGIZ = { normal: '.mmmmmmnnmmmttm.', sasir: '.mmmmmmnnmmmttm.', mutlu: '.mmmmmnmmnmmttm.' }

export const fistikRenk = (goz = 'acik', agiz, agiz2) => G(govde(GOZ[goz], agiz, agiz2), FP, 'fistik')
export const fistikHat = (goz, agiz, agiz2) => hatIc(fistikRenk(goz, agiz, agiz2), F_HAT)
export const fistikSiluet = () => siluet(fistikRenk(), F_SILUET)
