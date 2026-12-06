// Pixel+ Çizim Okulu (Ders 1-6) ve rehberli karakter metinleri.
// Kaynak metinler: pixel-game/rehber/cizim-okulu-ders-taslagi.md ve cizim-rehberi.md. Kart: tek fikir, 1-3 kısa cümle,
// terim ilk geçtiğinde parantezle açıklanır, her kartta bir örnek ve 3 seçenekli soru.

const s = (soru, secenekler, dogru, aciklama) => ({ soru, secenekler, dogru, aciklama })

export const dersler = [
  {
    id: 'ders-01', sira: 1, baslik: 'Piksel, küme ve çizgi',
    hedef: 'Temiz piksel kümeleri ve 1 px temiz çizgi çizmek.',
    kartlar: [
      {
        baslik: 'Küme nedir?',
        metin: ['Küme (aynı renkte yan yana duran piksel grubu) resmin yapı taşıdır.', 'Az ve büyük küme temiz görünür; çok küçük küme resmi kirletir.'],
        ornek: 'd1-kume',
        soru: s('Hangi elma daha temiz görünür?', ['Renkleri tek tek serpiştirilmiş olan', 'Renkleri büyük kümelerde toplanmış olan', 'İkisi aynı'], 1, 'Büyük kümeler göze düzenli gelir; serpiştirilmiş pikseller gürültü yapar.'),
      },
      {
        baslik: 'Yetim piksel gürültüdür',
        metin: ['Yetim piksel (hiçbir kümeye bağlı olmayan tek piksel) göze "kir" gibi gelir.', 'Yalnız göz parıltısı gibi bilerek koyduğun güçlü detayda kullan.'],
        ornek: 'd1-yetim',
        soru: s('Gözdeki tek beyaz piksel neden sorun değil?', ['Beyaz renk sayılmaz', 'Bilerek konmuş güçlü bir detay', 'Çok küçük olduğu için görünmez'], 1, 'Kasıtlı parıltı bir şey anlatır; rastgele tek pikseller ise gürültüdür.'),
      },
      {
        baslik: 'Çapraz piksel bağlanmaz',
        metin: ['Yalnız köşeden değen pikseller göze ayrı ayrı noktalar gibi görünür.', 'Bir parçanın tek parça okunmasını istiyorsan pikselleri yan yana koy.'],
        ornek: 'd1-capraz',
        soru: s('Toptaki parlak nokta neden ikinci karede daha iyi?', ['Pikseller yan yana, tek küme oldu', 'Daha fazla renk var', 'Daha büyük çizildi'], 0, 'Yan yana duran pikseller tek bir parlak alan gibi okunur; çapraz dizilenler dağınık noktalar gibi.'),
      },
      {
        baslik: 'Eğride düzenli parça boyu',
        metin: ['Eğri çizgi, düz parçaların basamak basamak dizilmesidir.', 'Parça boyları düzenli azalsın ya da artsın (5-3-2-1 gibi).', '4-1-3-1 gibi zıplayan boylar çizgiyi kırık gösterir.'],
        ornek: 'd1-egri',
        soru: s('Hangi dizi en yumuşak eğriyi verir?', ['3-1-3-1', '5-3-2-1', '2-4-1-3'], 1, 'Boylar sırayla azalınca eğri akıcı görünür.'),
      },
      {
        baslik: 'Çizgi 1 piksel',
        metin: ['Çizgi her yerde 1 piksel kalınlıkta olsun.', 'Önce rahat çiz, sonra 2 piksele kalınlaşan köşeleri ve fazla pikselleri sil.'],
        ornek: 'd1-cizgi',
        soru: s('Çizgide 2x2 koyu blok görürsen ne yaparsın?', ['Olduğu gibi bırakırım', 'Fazla pikselleri silip 1 px yaparım', 'Bloğu daha da büyütürüm'], 1, '2x2 blok çizgiyi orada kalınlaştırır; temizlenince çizgi düzgün akar.'),
      },
      {
        baslik: 'Dış hat ve seçici hat',
        metin: ['Dış hat (sprite\'ın, yani oyundaki hareketli resmin çevresindeki çizgi) onu arka plandan ayırır.', 'Seçici hat (selout): siyah yerine bölgenin koyu rengini kullan, ışık alan yanda bir ton aç.'],
        ornek: 'd1-hat',
        soru: s('Seçici hatta ışık alan taraftaki çizgi nasıl olur?', ['Daha koyu', 'Bir ton daha açık', 'Tamamen siyah'], 1, 'Işık gelen yanda hattı açmak resmi yumuşatır ve hacim verir.'),
      },
    ],
    prova: s('3-1-3-1 dizilen bir eğri neden kırık görünür?', ['Parça boyları zıplıyor, akış bozuluyor', 'Çok fazla renk kullanılmış', 'Çizgi 1 px kalınlıkta'], 0, 'Eğride parça boyları düzenli değişmeli; zıplayan boylar basamak gibi görünür.'),
    odev: {
      baslik: 'Üç küçük nesne',
      metin: ['16x16 kareye üç nesne çiz: anahtar, fener, kaset.', 'En fazla 4 renk kullan, yetim piksel bırakma, çizgi her yerde 1 px olsun.'],
      ad: 'odev-1-nesneler', genislik: 16, yukseklik: 16, tur: 'karakter', kareSayisi: 3, sureMs: 150,
      etiketler: [{ ad: 'anahtar', ilk: 0, son: 0, dongu: false }, { ad: 'fener', ilk: 1, son: 1, dongu: false }, { ad: 'kaset', ilk: 2, son: 2, dongu: false }],
      kontrol: { enFazlaRenk: 4, yetim: 'hata', ciftHat: true, kareSayisi: [3, 3], farkliKareler: true },
    },
    kaynak: 'S11 Fundamentals 1, S11 Outlines, DY',
  },
  {
    id: 'ders-02', sira: 2, baslik: 'Palet ve ton kaydırma',
    hedef: 'Dango ve Ringo\'nun renk dünyasını kuran kendi paletini yapmak.',
    kartlar: [
      {
        baslik: 'Rampa nedir?',
        metin: ['Rampa (koyudan açığa sıralı renk dizisi) bir yüzeyin gölgeden ışığa giden renkleridir.', 'Parlaklık her adımda düzenli artsın; 5 renk çoğu iş için yeter.'],
        ornek: 'd2-rampa',
        soru: s('Rampada renkler nasıl sıralanır?', ['Rastgele', 'Koyudan açığa', 'Doygundan soluğa'], 1, 'Rampa koyudan açığa düzenli giden bir dizidir.'),
      },
      {
        baslik: 'Ton kaydırma',
        metin: ['Ton kaydırma (koyulaşırken rengin tonunu da çevirmek) renkleri canlı tutar.', 'Koyuya giderken mora, açığa giderken sarıya kay; adım başı en fazla 20 derece.', 'Sadece siyah ve beyaz katmak rengi çamurlaştırır.'],
        ornek: 'd2-ton',
        soru: s('Turuncu bir rampanın koyu ucu hangi yöne kaymalı?', ['Mora-kırmızıya', 'Yeşile', 'Griye'], 0, 'Gölgeler soğuğa (mora) kayar; böylece hem koyu hem canlı kalır.'),
      },
      {
        baslik: 'Ortadaki renk en canlı',
        metin: ['Rampanın ortasındaki renk en doygun (en canlı) olsun.', 'Doygunluk uçlara doğru düşer ama hiç tamamen gri olmaz.'],
        ornek: 'd2-doygun',
        soru: s('5 renklik rampada en doygun renk kaçıncı sırada durur?', ['1. (en koyu)', '3. (ortada)', '5. (en açık)'], 1, 'Orta ton en canlıdır; uçlarda doygunluk düşer.'),
      },
      {
        baslik: 'Hem parlak hem doygun olmaz',
        metin: ['Çok parlak ve çok doygun renk bir arada göz yorar, "neon" gibi bağırır.', 'Parlaklık arttıkça doygunluğu biraz düşür.'],
        ornek: 'd2-parlak',
        soru: s('Rampanın açık ucunda doygunluğa ne yaparsın?', ['Artırırım', 'Biraz düşürürüm', 'Hiç dokunmam'], 1, 'Açık ve çok doygun renk neon gibi durur; doygunluğu düşürünce göz dinlenir.'),
      },
      {
        baslik: 'Sıcak ve soğuk',
        metin: ['Sıcak renk (kırmızı-turuncu-sarı) öne çıkar, soğuk renk (mavi-mor) geri çekilir.', 'Dango sıcak turuncu, Ringo soğuk mavi-mor: renk çemberinde karşılıklı, birbirini güçlendirir.'],
        ornek: 'd2-sicak-soguk',
        soru: s('Turuncunun renk çemberindeki karşılığı hangisi?', ['Mavi-mor', 'Kırmızı', 'Sarı'], 0, 'Karşılıklı (tamamlayıcı) renkler yan yana en güçlü kontrastı verir.'),
      },
    ],
    prova: s('5 renklik rampada en koyu ve en açık renk neden daha soluktur?', ['Doygunluk uçlarda düşer, ortası en canlı kalır', 'Uçlara gri karıştırmak zorunludur', 'Uçlar hep beyaz ve siyahtır'], 0, 'En canlı renk ortada (3. sırada) durur; uçlarda doygunluk biraz azalır ama sıfır olmaz.'),
    odev: {
      baslik: 'Dört rampa, dört top',
      metin: ['5 renklik 4 rampa yap: gövde (nötr), Dango (sıcak), Ringo (soğuk), gece (mor-lacivert).', 'Her rampayla bir kareye 16x16 bir top gölgele. Toplam palet en fazla 24 renk.'],
      ad: 'odev-2-rampalar', genislik: 16, yukseklik: 16, tur: 'karakter', kareSayisi: 4, sureMs: 400,
      etiketler: [{ ad: 'notr', ilk: 0, son: 0, dongu: false }, { ad: 'dango', ilk: 1, son: 1, dongu: false }, { ad: 'ringo', ilk: 2, son: 2, dongu: false }, { ad: 'gece', ilk: 3, son: 3, dongu: false }],
      kontrol: { enFazlaRenk: 24, enAzRenk: 12, paletRenk: [15, 24], kareSayisi: [4, 4], farkliKareler: true, yetim: 'uyari' },
    },
    kaynak: 'SLY PB1, S11 Shading, Lospec paletleri (Resurrect 64, Vitality 32)',
  },
  {
    id: 'ders-03', sira: 3, baslik: 'Işık ve gölge',
    hedef: 'Hacim veren gölge ve gerilim veren ışık kurmak.',
    kartlar: [
      {
        baslik: 'Tek ışık kaynağı',
        metin: ['Önce ışığın nereden geldiğini seç; varsayılan sol üst.', 'Sahnedeki her şey aynı yönden ışık alsın, yoksa resim dağılır.'],
        ornek: 'd3-tek-isik',
        soru: s('Işık sol üstten geliyorsa gölge nerede olur?', ['Sol üstte', 'Sağ altta', 'Her yerde eşit'], 1, 'Gölge ışığın tersine, sağ alt tarafa düşer.'),
      },
      {
        baslik: 'Yüzler düz renk',
        metin: ['Her yüzeyi çoğunlukla tek düz renkle boya.', 'İnce bantlarla geçiş (gradyan) yapmak pikseli bulanık ve "plastik" gösterir.'],
        ornek: 'd3-duz-yuz',
        soru: s('Küpün her yüzü kaç ana renkle boyanmalı?', ['Bir', 'Dört-beş bant', 'Her piksel ayrı'], 0, 'Düz yüzler net okunur; bant bant geçiş kirli görünür.'),
      },
      {
        baslik: 'Işığın türleri',
        metin: ['Sırayla ekle: taban renk, kendi gölgesi, yansıyan ışık (yerden sekip gelen hafif ışık), parlak nokta, düşen gölge.', 'Düşen gölgenin (yere vuran gölge) kenarı serttir.'],
        ornek: 'd3-isik-turleri',
        soru: s('Yansıyan ışık nereye konur?', ['Işıklı tarafın ortasına', 'Gölgeli tarafın kenarına', 'Topun tam tepesine'], 1, 'Yerden seken ışık gölgenin dış kenarını hafifçe aydınlatır.'),
      },
      {
        baslik: 'Alttan ışık = korku',
        metin: ['Işık alttan gelince gölgeler yukarı döner, yüz ürkütücü olur.', 'Renkli (turuncu, mor) alttan ışık gerilim sahnelerinde çok güçlüdür.'],
        ornek: 'd3-alttan',
        soru: s('Alttan ışıkta kaş ve burnun gölgesi nereye düşer?', ['Aşağıya', 'Yukarıya', 'Hiç gölge olmaz'], 1, 'Işık aşağıdan gelince gölgeler yukarı, alına doğru düşer.'),
      },
      {
        baslik: 'Dither\'ı az kullan',
        metin: ['Dither (iki rengi satranç deseniyle karıştırmak) yeni renk eklemeden geçiş yapar.', 'Yalnız renk sınırında ince bir şerit yeter; her yere koyarsan resim karıncalanır.'],
        ornek: 'd3-dither',
        soru: s('Dither en iyi nerede işe yarar?', ['Her yüzeyde', 'İki renk bandının sınırında', 'Dış hatta'], 1, 'Sınırdaki ince dither geçişi yumuşatır; fazlası gürültü yapar.'),
      },
    ],
    prova: s('Düşen gölgenin kenarı sert mi yumuşak mı olur?', ['Sert', 'Yumuşak', 'Hiç kenarı olmaz'], 0, 'Yere düşen gölge sert kenarlıdır; nesnenin kendi gölgesi ise daha yumuşak geçer.'),
    odev: {
      baslik: 'Küp ve top, iki ışıkla',
      metin: ['32x32 kareye bir küp ve bir top çiz; her birini iki kez: üstten ışık ve alttan renkli ışık.', 'Alttan ışık için Dango turuncusunu ya da Ringo morunu kullan. Toplam 4 kare.'],
      ad: 'odev-3-isik', genislik: 32, yukseklik: 32, tur: 'karakter', kareSayisi: 4, sureMs: 400,
      etiketler: [{ ad: 'kup-ust', ilk: 0, son: 0, dongu: false }, { ad: 'kup-alt', ilk: 1, son: 1, dongu: false }, { ad: 'kure-ust', ilk: 2, son: 2, dongu: false }, { ad: 'kure-alt', ilk: 3, son: 3, dongu: false }],
      kontrol: { kareSayisi: [4, 4], farkliKareler: true, enFazlaRenk: 16, yetim: 'uyari' },
    },
    kaynak: 'S11 Shading, S11 Illumination Techniques, DY',
  },
  {
    id: 'ders-04', sira: 4, baslik: 'Siluet ve karakter tasarımı',
    hedef: 'Ana karakterin okunur siluetini ve model sheet\'ini kurmak.',
    kartlar: [
      {
        baslik: 'Siluet önce gelir',
        metin: ['Siluet (tek renkle doldurulmuş dış biçim) izleyicinin ilk gördüğü şeydir.', 'İyi bir karakter renksiz, tek renk hâlinde bile tanınır.'],
        ornek: 'd4-siluet',
        soru: s('Siluet testi neye bakar?', ['Renklerin uyumuna', 'Tek renkte biçimin tanınmasına', 'Dış hattın kalınlığına'], 1, 'Renk yokken de karakter tanınıyorsa biçim güçlüdür.'),
      },
      {
        baslik: 'Güçlü tanınma öğesi',
        metin: ['Siluete onu hemen tanıtan bir öğe ekle: sivri saç, uzun atkı, büyük şapka gibi.', 'Bu öğe karanlıkta ve hızlı dövüşte de karakteri ayırt ettirir.'],
        ornek: 'd4-taninma',
        soru: s('Hangi siluet daha akılda kalır?', ['Yuvarlak, öğesiz baş', 'Sivri saç ve savrulan atkı', 'İkisi aynı'], 1, 'Belirgin bir öğe siluete kimlik verir.'),
      },
      {
        baslik: 'Tehlike dili',
        metin: ['Yuvarlak biçimler dost, sivri ve keskin biçimler tehlikeli okunur.', 'Boss\'larda uzun uzuv, diken ve yılan biçimi kullan.'],
        ornek: 'd4-tehlike',
        soru: s('Bir boss\'u tehlikeli göstermek için hangisi?', ['Yumuşak, yuvarlak hatlar', 'Sivri, keskin kenarlar', 'Pastel renkler'], 1, 'Keskin kenarlar ve dikenler göze "tehlike" der.'),
      },
      {
        baslik: 'Siluet, renk, gölge, hat',
        metin: ['Çizim sırası: siluet, büyük alanlara taban renk, ışık ve gölge, en sonda dış hat ve detay.', 'Detaya erken girme; biçim oturmadan detay boşa gider.'],
        ornek: 'd4-sira',
        soru: s('Taban renkten hemen sonra ne gelir?', ['Dış hat', 'Işık ve gölge', 'Animasyon'], 1, 'Önce büyük ışık-gölge alanları bloklanır, detay ve hat sona kalır.'),
      },
      {
        baslik: 'Model sheet',
        metin: ['Model sheet (karakterin tüm sabit bilgilerini toplayan tek sayfa): duruş, siluet, palet şeridi, birkaç ifade.', 'Her yeni animasyonda bu sayfayı aç, renkleri buradan pipetle al.'],
        ornek: 'd4-model',
        soru: s('Model sheet ne işe yarar?', ['Karakter zamanla "kaymasın" diye', 'Oyunu hızlandırmak için', 'Dış hattı otomatik çizmek için'], 0, 'Aynı sayfadan çalışınca karakter her animasyonda aynı kalır.'),
      },
    ],
    prova: s('Siluet oyunda en çok hangi anda işe yarar?', ['Menüde', 'Karanlık arenada, hızlı dövüşte', 'Yükleme ekranında'], 1, 'Detay görünmediğinde karakteri biçiminden tanırsın.'),
    odev: {
      baslik: 'Altı siluet, bir seçim',
      metin: ['48x48 karelerde 6 farklı tek renk siluet çiz (karakter ~32 px boy).', 'Birini seç ve 7. karede renklendir.', 'İstersen ayrı bir dosyada model sheet yap: duruş, palet şeridi, 3 ifade.'],
      ad: 'odev-4-siluet', genislik: 48, yukseklik: 48, tur: 'karakter', kareSayisi: 7, sureMs: 400,
      etiketler: [{ ad: 'siluetler', ilk: 0, son: 5, dongu: false }, { ad: 'secilen', ilk: 6, son: 6, dongu: false }],
      kontrol: { kareSayisi: [7, 7], farkliKareler: true, boy: [28, 36], yetim: 'uyari', bosAlan: 'uyari' },
    },
    kaynak: 'S11 Character Design 1, S11 Portraits (çizim sırası), DY (çevir ve gri yap testi)',
  },
  {
    id: 'ders-05', sira: 5, baslik: 'Animasyon temelleri ve bekleme (idle)',
    hedef: 'İlk canlı karakter: nefes alan bekleme animasyonu.',
    kartlar: [
      {
        baslik: 'Her şey zamanlama',
        metin: ['Az kareyle iyi animasyonun sırrı zamanlamadır (her karenin ekranda kalma süresi).', 'Aynı 4 çizim, tepede uzun beklenince ağırlık kazanır. ms = milisaniye; 1000 ms = 1 saniye.'],
        ornek: 'd5-zamanlama',
        soru: s('Topun tepede asılı kalmış gibi durması için ne yaparsın?', ['Tepe karesinin süresini uzatırım', 'Daha çok renk eklerim', 'Topu büyütürüm'], 0, 'Uzun süren kare göze "bekleme" olarak okunur.'),
      },
      {
        baslik: 'Anahtar kare ve ara kare',
        metin: ['Anahtar kare (hareketi tanımlayan önemli poz) önce çizilir; hareket yalnız onlarla da okunmalı.', 'Ara kare (iki anahtar arasındaki geçiş) sonra eklenir; fazlası hareketi ağırlaştırır.'],
        ornek: 'd5-anahtar',
        soru: s('Önce hangileri çizilir?', ['Ara kareler', 'Anahtar kareler', 'Fark etmez'], 1, 'Anahtar kareler hareketi kurar, ara kareler onu yumuşatır.'),
      },
      {
        baslik: 'Onion skin',
        metin: ['Onion skin (önceki ve sonraki kareyi soluk gösterme) ara kareyi doğru yere koymanı sağlar.', 'Soluk kareye bakarak ne kadar ilerlediğini görürsün.'],
        ornek: 'd5-onion',
        soru: s('Onion skin ekranda neyi gösterir?', ['Önceki kareyi soluk olarak', 'Paleti', 'Dış hattı'], 0, 'Soluk kare referanstır; çıktıya girmez.'),
      },
      {
        baslik: 'Easing: hızlan, yavaşla',
        metin: ['Gerçekte hiçbir şey sabit hızla gitmez; easing (hızlanıp yavaşlama) ekle.', 'Kareler arası mesafe hızı anlatır: uçlarda sık, ortada seyrek.'],
        ornek: 'd5-easing',
        soru: s('Alttaki top neden daha canlı görünür?', ['Uçlarda yavaşlayıp ortada hızlanıyor', 'Rengi mavi', 'Daha çok karesi var'], 0, 'İki top da aynı kare sayısında; fark yalnız aralıklarda.'),
      },
      {
        baslik: '2 ve 4 karelik idle',
        metin: ['En basit idle (bekleme animasyonu) 2 kare: gövde 1 px iner, sonra kalkar.', '4 kareye çıkınca saç ya da pelerin bir kare geriden gelir; karakter canlanır.'],
        ornek: 'r3-idle',
        soru: s('Pelerinin bir kare geriden gelmesi neyi sağlar?', ['Daha az renk', 'Daha canlı, doğal hareket', 'Daha hızlı oyun'], 1, 'Gecikmeli takip eden parça (ikincil hareket) ağırlık ve canlılık katar.'),
      },
    ],
    prova: s('Sadece yukarı-aşağı oynayan idle neden sıkıcı görünür?', ['Tek yönlü hareket mekanik durur; ikincil hareket yok', 'Çok yavaş oynar', 'Kare sayısı çok fazladır'], 0, 'Saç, pelerin ya da kolların geriden gelmesi ve biraz yatay hareket idle\'ı canlandırır.'),
    odev: {
      baslik: 'Nefes alan karakter',
      metin: ['Önce 2 kare çiz: gövde 1 px aşağı, sonra yukarı.', 'Sonra 4 kareye çıkar: saç ya da pelerin bir kare geriden gelsin.', '48x48, kare başı 150-200 ms. Bitince oyunda dene.'],
      ad: 'odev-5-idle', genislik: 48, yukseklik: 48, tur: 'karakter', kareSayisi: 4, sureMs: 180,
      etiketler: [{ ad: 'bekle', ilk: 0, son: 3, dongu: true }],
      kontrol: { kareSayisi: [4, 4], sureMs: [150, 200], farkliKareler: true, boy: [28, 36], yetim: 'uyari', ciftHat: true },
    },
    kaynak: 'S11 Character Idle, S11 Planning, S11 Easings, SLY PB8, SLY PB60',
  },
  {
    id: 'ders-06', sira: 6, baslik: 'Yürüme ve koşu',
    hedef: 'Oyunda en çok görülecek döngüyü kurmak.',
    kartlar: [
      {
        baslik: 'Yürümenin pozları',
        metin: ['Önemli pozlar: temas (ön ayak yere değer), en alçak, geçiş (bacaklar yan yana), en yüksek.', 'Sonra her şeyi öteki bacakla tekrarla.', 'Kuklada yakın kol-bacak turuncu, uzak olanlar mavi (derinliği renkle gösterme).'],
        ornek: 'd6-yuru',
        soru: s('Gövde hangi pozda en aşağıdadır?', ['Temastan hemen sonra (en alçak)', 'Geçişte', 'En yüksekte'], 0, 'Ayak yere basınca ağırlık iner; gövde en alçak pozda en aşağıdadır.'),
      },
      {
        baslik: 'Kollar karşı bacakla',
        metin: ['Sağ bacak öndeyken sol kol öndedir; kol her zaman karşı bacakla sallanır.', 'Aynı taraf kol ve bacak birlikte giderse yürüyüş robot gibi durur.'],
        ornek: 'd6-kol-bacak',
        soru: s('Yakın bacak öndeyken yakın kol nerededir?', ['Önde', 'Arkada', 'Yanda sabit'], 1, 'Kol karşı bacakla eşleşir; yakın bacak öndeyse yakın kol geride.'),
      },
      {
        baslik: 'Koşunun 4 pozu',
        metin: ['Sıçrama (iki ayak havada), düşüş (en geniş), temas (ön bacak düz), toparlanma (en alçak).', 'Sonra öteki bacakla tekrar: 8 kare, kare başı 80 ms.', 'Gövde öne eğik, kollar dirsekten bükük.'],
        ornek: 'd6-kos',
        soru: s('Koşuda iki ayağın da havada olduğu poz hangisi?', ['Temas', 'Sıçrama', 'Toparlanma'], 1, 'Sıçrama, koşuyu yürümeden ayıran havada kalma anıdır.'),
      },
      {
        baslik: 'Kare azalınca süre uzar',
        metin: ['8 karelik koşudan toparlanmayı atınca 6 kare, sıçramayı da atınca 4 kare kalır.', '4 karede süreyi iki katına çıkar (80 ms yerine 160 ms); hareket yine okunur.'],
        ornek: 'd6-kos-4',
        soru: s('Kareleri yarıya indirince kare süresine ne olur?', ['Yarıya iner', 'İki katına çıkar', 'Aynı kalır'], 1, 'Toplam döngü süresi aynı kalsın diye her kare iki kat uzun gösterilir.'),
      },
      {
        baslik: 'Koşuyu yürümeden türet',
        metin: ['Yürüme temasını al: gövdeyi öne eğ, adımı uzat, kolları bük, hızlandır.', 'Önce detaysız kuklayla oynat, sonra karakteri giydir; iş yarıya iner.'],
        ornek: 'd6-turet',
        soru: s('Yürümeden koşu türetirken gövdeye ne olur?', ['Geriye yaslanır', 'Öne eğilir', 'Hiç değişmez'], 1, 'Öne eğik gövde hız ve itme hissi verir.'),
      },
    ],
    prova: s('8 karelik koşuyu 4 kareye indirince kare süresi ne olmalı?', ['Yarısı: 40 ms', 'İki katı: 160 ms', 'Aynı: 80 ms'], 1, 'Kare sayısı yarıya inince her kare iki kat uzun gösterilir (80 → 160 ms).'),
    odev: {
      baslik: 'Altı karelik koşu',
      metin: ['Önce detaysız bir kuklayla 6 karelik koşu çiz (48x48, kare başı 80-100 ms).', 'Oynayınca karakterini üstüne giydir.', 'İstersen ayrı dosyada 6 karelik yürüme de yap (100-120 ms).'],
      ad: 'odev-6-kosu', genislik: 48, yukseklik: 48, tur: 'karakter', kareSayisi: 6, sureMs: 90,
      etiketler: [{ ad: 'kos', ilk: 0, son: 5, dongu: true }],
      kontrol: { kareSayisi: [6, 6], sureMs: [80, 100], farkliKareler: true, boy: [26, 38], yetim: 'uyari' },
    },
    kaynak: 'S11 Walk Cycle, S11 Run Cycle, SLY PB8, SLY PB60, SLY PB64 (kukla şablon)',
  },
]

export const rehberler = [
  {
    id: 'rehber-1', sira: 1, karakter: 'Kirby', zorluk: 'Kolay', genislik: 16, yukseklik: 16, renkSiniri: 4,
    ozet: '16x16 karede yuvarlak, sevimli bir karakter çizeceksin. En fazla 4 renk.',
    ornekAd: 'Fıstık (özgün örnek karakter)',
    adimlar: [
      {
        id: 'siluet', baslik: 'Siluet', yonerge: 'Tek renkle dış biçimi doldur. Yalnız biçime bak, detay yok.',
        tarif: 'Kirby: neredeyse tam yuvarlak gövde, iki yanda kısa yuvarlak kollar, altta iki büyük oval ayak.',
        ornek: 'r1-siluet', kontrol: { tekRenk: true, boy: [12, 16], yetim: 'uyari', bosAlan: 'uyari' },
      },
      {
        id: 'renk', baslik: 'Renk', yonerge: 'Büyük alanları taban renkle boya, gözleri koy. Gerekirse bir gölge tonu ekle.',
        tarif: 'Kirby: açık pembe gövde, koyu kırmızı ayaklar, dikey oval koyu mavi gözler, yanaklarda pembe allık.',
        ornek: 'r1-renk', kontrol: { enFazlaRenk: 4, enAzRenk: 2, yetim: 'uyari' },
      },
      {
        id: 'hat', baslik: 'Dış hat', yonerge: 'Dış kenara 1 px koyu hat çek. 2x2 koyu blok bırakma.',
        tarif: 'Kirby: hat koyu ve ince; gövdenin, kolların ve ayakların çevresini sarar.',
        ornek: 'r1-hat', kontrol: { enFazlaRenk: 4, ciftHat: true, yetim: 'uyari' },
      },
      {
        id: 'kirp', baslik: 'Göz kırpma', yonerge: 'İkinci kare ekle: gözleri kapalı çiz. İlk kare uzun, kırpma kısa kalsın.',
        tarif: 'Kirby: kırparken oval gözler ince yatay çizgiye döner; gerisi aynı kalır.',
        ornek: 'r1-kirp', kontrol: { kareSayisi: [2, 2], farkliKareler: true, enFazlaRenk: 4, sureMs: [80, 4000] },
      },
    ],
  },
  {
    id: 'rehber-2', sira: 2, karakter: 'Gon', zorluk: 'Orta', genislik: 32, yukseklik: 32, renkSiniri: 10,
    ozet: '32x32 karede sivri saçlı bir çocuk çizeceksin. Yaklaşık 8 renk, gölge tek ışık kaynağından.',
    ornekAd: 'Poyraz (özgün örnek karakter)',
    adimlar: [
      {
        id: 'siluet', baslik: 'Siluet', yonerge: 'Tek renkle biçimi doldur. Sivri saç siluette hemen okunmalı.',
        tarif: 'Gon: yukarı dikilmiş, uçları sivri, gür saç; kısa gövde, şort, iri botlar; sırtında olta.',
        ornek: 'r2-siluet', kontrol: { tekRenk: true, boy: [24, 32], yetim: 'uyari', bosAlan: 'uyari' },
      },
      {
        id: 'palet', baslik: 'Palet', yonerge: 'Çizmeden önce paleti hazırla: her bölgeye bir taban ve bir gölge rengi, bir de hat rengi.',
        tarif: 'Gon: siyah saç (uçlara doğru koyu yeşil), yeşil ceket, yeşil şort, açık ten, kahverengi bot, koyu gözler.',
        ornek: 'r2-palet', kontrol: { paletRenk: [6, 10] },
      },
      {
        id: 'duz', baslik: 'Düz renk', yonerge: 'Her bölgeyi tek taban renkle boya. Henüz gölge yok.',
        tarif: 'Gon: saç, yüz, ceket, şort ve botlar ayrı düz alanlar; gözler iri ve yuvarlak.',
        ornek: 'r2-duz', kontrol: { enFazlaRenk: 10, enAzRenk: 5, yetim: 'uyari', bosAlan: 'uyari' },
      },
      {
        id: 'golge', baslik: 'Gölge', yonerge: 'Işık sol üstten gelsin. Her bölgenin sağ ve alt tarafına gölge rengini koy.',
        tarif: 'Gon: saç tutamlarının alt-sağ yanı koyu, yüzde kâkülün altında gölge, ceketin sağ yanı koyu.',
        ornek: 'r2-golge', kontrol: { enFazlaRenk: 10, enAzRenk: 7, yetim: 'uyari' },
      },
      {
        id: 'hat', baslik: 'Dış hat', yonerge: 'Dış kenara 1 px koyu hat çek; köşelerde çift kalınlık bırakma.',
        tarif: 'Gon: saç uçları hat ile keskin biter; hat koyu, neredeyse siyah.',
        ornek: 'r2-hat', kontrol: { enFazlaRenk: 10, ciftHat: true, yetim: 'uyari' },
      },
      {
        id: 'idle', baslik: '2 karelik idle', yonerge: 'Kareyi kopyala; ikinci karede baş ve gövdeyi 1 px aşağı al, ayaklar yerinde kalsın.',
        tarif: 'Gon: nefes alırken omuzlar ve baş hafifçe iner; botlar yerden kalkmaz.',
        ornek: 'r2-idle', kontrol: { kareSayisi: [2, 2], farkliKareler: true, enFazlaRenk: 10, sureMs: [150, 800] },
      },
    ],
  },
  {
    id: 'rehber-3', sira: 3, karakter: 'Levi', zorluk: 'Zor', genislik: 48, yukseklik: 48, renkSiniri: 14,
    ozet: '48x48 karede ~32 px boyunda pelerinli bir figür çizeceksin. Yaklaşık 14 renk, rampalar ton kaydırmalı.',
    ornekAd: 'Ayla (özgün örnek karakter)',
    adimlar: [
      {
        id: 'siluet', baslik: 'Siluet', yonerge: 'Tek renkle biçimi doldur; karakter ~32 px boy. Pelerinin kenarı siluete hareket katsın.',
        tarif: 'Levi: kısa boylu, düz duruşlu; omuzlardan dizlere inen pelerin, kısa düz saç, belde iki yanda kılıç kabzaları.',
        ornek: 'r3-siluet', kontrol: { tekRenk: true, boy: [28, 36], yetim: 'uyari', bosAlan: 'uyari' },
      },
      {
        id: 'palet', baslik: 'Rampalı palet', yonerge: 'Her malzeme için koyudan açığa bir rampa yap; koyuya giderken mora, açığa giderken sarıya kay.',
        tarif: 'Levi: koyu yeşil pelerin, kahverengi deri kayışlar, beyaz gömlek, açık ten, gri-gümüş metal, siyah saç.',
        ornek: 'r3-palet', kontrol: { paletRenk: [10, 16] },
      },
      {
        id: 'renk', baslik: 'Renk', yonerge: 'Her bölgeyi rampasının orta rengiyle düz boya.',
        tarif: 'Levi: pelerin ve ceket yeşil-kahve, gömlek ve kravat beyaz, kayışlar vücudu çapraz sarar.',
        ornek: 'r3-renk', kontrol: { enFazlaRenk: 14, enAzRenk: 5, yetim: 'uyari', bosAlan: 'uyari' },
      },
      {
        id: 'golge', baslik: 'Gölge', yonerge: 'Işık sol üstten. Sağ yanlara ve pelerin kıvrımlarına rampanın koyu tonlarını koy; sol üste bir açık ton.',
        tarif: 'Levi: pelerin kıvrımları dikey koyu çizgiler; kâkül alnına gölge düşürür.',
        ornek: 'r3-golge', kontrol: { enFazlaRenk: 14, enAzRenk: 8, yetim: 'uyari' },
      },
      {
        id: 'hat', baslik: 'Seçici dış hat', yonerge: 'Dış hattı siyah yerine her bölgenin en koyu rengiyle çiz; ışık alan sol üst kenarda bir ton aç.',
        tarif: 'Levi: pelerinin hattı koyu yeşil, ten hattı koyu kahve; ışıklı omuzda hat açılır.',
        ornek: 'r3-hat', kontrol: { enFazlaRenk: 14, ciftHat: true, halkaEnAzRenk: 3, yetim: 'uyari' },
      },
      {
        id: 'idle', baslik: '4 karelik idle', yonerge: 'Gövde 2. karede 1 px insin, 4. karede kalksın. Pelerin aynı hareketi bir kare geriden yapsın.',
        tarif: 'Levi: kollar kavuşturulmuş ya da yanda; pelerin ucu gövdenin arkasından bir kare geç iner.',
        ornek: 'r3-idle', kontrol: { kareSayisi: [4, 4], farkliKareler: true, enFazlaRenk: 14, sureMs: [120, 250], boy: [28, 36] },
      },
    ],
  },
]
