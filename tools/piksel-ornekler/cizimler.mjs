import { fistikRenk, fistikHat, fistikSiluet, F_HAT } from './fistik.mjs'
import { poyrazDuz, poyrazGolge, poyrazHat, poyrazSiluet, poyrazNefes, poyrazPalet, P_HAT } from './poyraz.mjs'
import { aylaDuz, aylaGolge, aylaHat, aylaSiluet, aylaIdle, aylaPalet, A_HAT } from './ayla.mjs'
import * as d1 from './ders1.mjs'
import * as d2 from './ders2.mjs'
import * as d3 from './ders3.mjs'
import * as d4 from './ders4.mjs'
import * as d5 from './ders5.mjs'
import * as k from './kukla.mjs'

const ders1 = [
  { ad: 'd1-kume', w: 16, h: 16, kareler: [d1.elmaGurultu(), d1.elma()], sureMs: [1200, 1200], kareAdlari: ['gürültülü', 'temiz kümeler'], haric: [[0, 0, 0, 15, 15]] },
  { ad: 'd1-yetim', w: 16, h: 16, kareler: [d1.mantarYetim(), d1.mantarTemiz()], sureMs: [1200, 1200], kareAdlari: ['yetim pikseller', 'temiz + kasıtlı parıltı'], haric: [[0, 0, 0, 15, 15]], kasitli: d1.MANTAR_PARILTI.map(([x, y]) => [1, x, y]), hatRenk: [d1.MANTAR_HAT] },
  { ad: 'd1-capraz', w: 16, h: 16, kareler: [d1.topCapraz(), d1.topYanyana()], sureMs: [1200, 1200], kareAdlari: ['çapraz dizili', 'yan yana'] },
  { ad: 'd1-egri', w: 16, h: 16, kareler: [d1.egriKirik(), d1.egriDuzgun()], sureMs: [1200, 1200], kareAdlari: ['zıplayan parçalar', 'düzenli parçalar'] },
  { ad: 'd1-cizgi', w: 16, h: 16, kareler: [d1.paraKalin(), d1.paraTemiz()], sureMs: [1200, 1200], kareAdlari: ['kalın yerler', '1 px çizgi'], hatRenk: [d1.PARA_HAT_RENK], haric: [[0, 0, 0, 15, 15]] },
  { ad: 'd1-hat', w: 16, h: 16, kareler: [d1.elmaHatsiz(), d1.elmaSiyah(), d1.elmaSecici()], sureMs: [1000, 1000, 1000], kareAdlari: ['hat yok', 'siyah hat', 'seçici hat'] },
]
const ders2 = [
  { ad: 'd2-rampa', w: 32, h: 16, kareler: d2.rampaAdim(), sureMs: [1000, 1000, 1400], kareAdlari: ['5 renklik rampa', 'tek renk', 'rampayla gölge'] },
  { ad: 'd2-ton', w: 32, h: 16, kareler: d2.tonKaydirma(), sureMs: [1400, 1400], kareAdlari: ['siyah-beyaz katarak', 'ton kaydırarak'] },
  { ad: 'd2-doygun', w: 32, h: 16, kareler: d2.doygunluk(), sureMs: [1400, 1400], kareAdlari: ['uçlar doygun', 'ortası canlı'] },
  { ad: 'd2-parlak', w: 32, h: 16, kareler: d2.parlakDoygun(), sureMs: [1400, 1400], kareAdlari: ['parlak + doygun', 'dengeli'] },
  { ad: 'd2-sicak-soguk', w: 32, h: 16, kareler: d2.sicakSoguk(), sureMs: [1400, 1400], kareAdlari: ['nötr', 'sıcak + soğuk'] },
]
const ders3 = [
  { ad: 'd3-tek-isik', w: 32, h: 16, kareler: d3.tekIsik(), sureMs: [1400, 1400], kareAdlari: ['iki yönden ışık', 'tek ışık: sol üst'] },
  { ad: 'd3-duz-yuz', w: 16, h: 16, kareler: [d3.kupGradyan(), d3.kupDuz()], sureMs: [1400, 1400], kareAdlari: ['bantlı geçiş', 'düz yüzler'] },
  { ad: 'd3-isik-turleri', w: 32, h: 32, kareler: d3.isikTurleri(), sureMs: [900, 900, 900, 900, 1500], kareAdlari: ['taban renk', 'kendi gölgesi', 'yansıyan ışık', 'parlak nokta', 'düşen gölge'] },
  { ad: 'd3-alttan', w: 32, h: 32, kareler: d3.alttanIsik(), sureMs: [1400, 1400], kareAdlari: ['üstten ışık', 'alttan turuncu ışık'] },
  { ad: 'd3-dither', w: 32, h: 16, kareler: d3.dither(), sureMs: [1200, 1200, 1200], kareAdlari: ['dither yok', 'sınırda az dither', 'her yerde dither'], haric: [[2, 0, 0, 31, 15]] },
]
const ders4 = [
  { ad: 'd4-siluet', w: 32, h: 32, kareler: d4.siluetler(), sureMs: [1200, 1200, 1200], kareAdlari: ['yuvarlak dost', 'sivri saçlı çocuk', 'dikenli yaratık'] },
  { ad: 'd4-taninma', w: 32, h: 32, kareler: d4.taninma(), sureMs: [1400, 1400], kareAdlari: ['öğe yok', 'sivri saç + atkı'] },
  { ad: 'd4-tehlike', w: 32, h: 32, kareler: d4.tehlike(), sureMs: [1400, 1400], kareAdlari: ['yuvarlak: dost', 'sivri: tehlike'], kasitli: d4.BALCIK_PARILTI.map(([x, y]) => [0, x, y]) },
  { ad: 'd4-sira', w: 32, h: 32, kareler: [poyrazSiluet(), poyrazDuz(), poyrazGolge(), poyrazHat()], sureMs: [900, 900, 900, 1400], kareAdlari: ['siluet', 'taban renk', 'ışık ve gölge', 'dış hat ve detay'], hatRenk: [P_HAT] },
  { ad: 'd4-model', w: 64, h: 32, kareler: d4.modelKareleri(), sureMs: [2400, 160], animAd: 'sayfa' },
]
const ders5 = [
  { ad: 'd5-zamanlama', w: 32, h: 32, kareler: d5.zipla(), sureMs: [90, 110, 340, 110], kareAdlari: ['yer', 'çıkış', 'tepe (uzun)', 'iniş'], animAd: 'zipla' },
  { ad: 'd5-anahtar', w: 32, h: 32, kareler: d5.anahtarAra(), sureMs: [260, 140, 260, 140], kareAdlari: ['anahtar', 'ara', 'anahtar', 'ara'], animAd: 'salin' },
  { ad: 'd5-onion', w: 32, h: 32, kareler: d5.onion(), sureMs: [260, 140, 260, 140], kareAdlari: ['önceki soluk', 'önceki soluk', 'önceki soluk', 'önceki soluk'], animAd: 'salin' },
  { ad: 'd5-easing', w: 48, h: 24, kareler: d5.easing(), sureMs: Array(8).fill(110), animAd: 'git-gel' },
]
const ders6 = [
  { ad: 'd6-yuru', w: 48, h: 48, kareler: k.yurume(), sureMs: Array(8).fill(120), kareAdlari: k.YURU_ADLAR, animAd: 'yuru', pivot: [24, 45], haric: [[3, 19, 32, 25, 41], [7, 19, 32, 25, 41]] },
  { ad: 'd6-kol-bacak', w: 48, h: 48, kareler: k.kolBacak(), sureMs: [1400, 1400], kareAdlari: ['yanlış: aynı taraf', 'doğru: karşı taraf'], pivot: [24, 45] },
  { ad: 'd6-kos', w: 48, h: 48, kareler: k.kosu8(), sureMs: Array(8).fill(80), kareAdlari: [...k.KOS_ADLAR, ...k.KOS_ADLAR.map((a) => a + ' (öteki bacak)')], animAd: 'kos', pivot: [24, 45] },
  { ad: 'd6-kos-4', w: 48, h: 48, kareler: k.kosu4(), sureMs: Array(4).fill(160), kareAdlari: ['düşüş', 'temas', 'düşüş (öteki)', 'temas (öteki)'], animAd: 'kos', pivot: [24, 45] },
  { ad: 'd6-turet', w: 48, h: 48, kareler: k.turet(), sureMs: [1400, 1400], kareAdlari: ['yürüme teması', 'koşu teması'], pivot: [24, 45] },
]
const r1 = [
  { ad: 'r1-siluet', w: 16, h: 16, kareler: [fistikSiluet()], sureMs: [1000] },
  { ad: 'r1-renk', w: 16, h: 16, kareler: [fistikRenk()], sureMs: [1000] },
  { ad: 'r1-hat', w: 16, h: 16, kareler: [fistikRenk(), fistikHat()], sureMs: [900, 1400], kareAdlari: ['hat yok', 'dış hat'], hatRenk: [F_HAT] },
  { ad: 'r1-kirp', w: 16, h: 16, kareler: [fistikHat('acik'), fistikHat('kapali')], sureMs: [2200, 140], kareAdlari: ['açık', 'kırp'], animAd: 'kirp', hatRenk: [F_HAT] },
]
const r2 = [
  { ad: 'r2-siluet', w: 32, h: 32, kareler: [poyrazSiluet()], sureMs: [1000] },
  { ad: 'r2-palet', w: 32, h: 32, kareler: [poyrazPalet()], sureMs: [1000], tur: 'karakter' },
  { ad: 'r2-duz', w: 32, h: 32, kareler: [poyrazDuz()], sureMs: [1000] },
  { ad: 'r2-golge', w: 32, h: 32, kareler: [poyrazDuz(), poyrazGolge()], sureMs: [900, 1400], kareAdlari: ['düz renk', 'gölgeli'] },
  { ad: 'r2-hat', w: 32, h: 32, kareler: [poyrazGolge(), poyrazHat()], sureMs: [900, 1400], kareAdlari: ['hat yok', 'dış hat'], hatRenk: [P_HAT] },
  { ad: 'r2-idle', w: 32, h: 32, kareler: [poyrazHat(), poyrazNefes()], sureMs: [450, 450], kareAdlari: ['nefes ver', 'nefes al (1 px aşağı)'], hatRenk: [P_HAT], pivot: [16, 30] },
]
const r3 = [
  { ad: 'r3-siluet', w: 48, h: 48, kareler: [aylaSiluet()], sureMs: [1000] },
  { ad: 'r3-palet', w: 48, h: 48, kareler: [aylaPalet()], sureMs: [1000] },
  { ad: 'r3-renk', w: 48, h: 48, kareler: [aylaDuz()], sureMs: [1000] },
  { ad: 'r3-golge', w: 48, h: 48, kareler: [aylaDuz(), aylaGolge()], sureMs: [900, 1400], kareAdlari: ['düz renk', 'gölgeli'] },
  { ad: 'r3-hat', w: 48, h: 48, kareler: [aylaGolge(), aylaHat()], sureMs: [900, 1400], kareAdlari: ['hat yok', 'seçici hat'], hatRenk: [A_HAT] },
  { ad: 'r3-idle', w: 48, h: 48, kareler: aylaIdle(), sureMs: [180, 180, 180, 180], kareAdlari: ['duruş', 'gövde iner', 'pelerin iner', 'gövde kalkar'], hatRenk: [A_HAT], pivot: [24, 44], kenarDenetimi: true },
]
export const ornekler = [...ders1, ...ders2, ...ders3, ...ders4, ...ders5, ...ders6, ...r1, ...r2, ...r3]
