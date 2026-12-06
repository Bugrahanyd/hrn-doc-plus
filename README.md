# HRN DOC+

**An all-in-one Android tablet app: file manager, handwriting notebook, design canvas and pixel-art studio in a single app that works without internet.**

> Built with Claude Code assistance. / Claude Code yardımıyla geliştirildi.

![HRN DOC+ side menu with Files, Pen+, Creativity+, Pixel+, Trash, Cleaner and Settings](docs/hrndoc-panel.webp)
![Pixel+ editor with drawing tools, a layer list with opacity, a colour palette and animation frames](docs/hrndoc-pixel.webp)
*Screenshots of the app on a tablet screen. Top: the main menu. Bottom: the Pixel+ editor with layers, palette and frames. The interface is in Turkish.*

## English

### What it does
- **Files**: an ad-free file manager (copy, move, rename, a trash bin you can restore from, image viewer, audio/video player) that also opens PDF and PowerPoint files offline.
- **Pen+**: a handwriting notebook for a stylus; turns handwriting into text on the device itself (no cloud).
- **Creativity+ and Pixel+**: a free-form design canvas, and a pixel-art editor with layers, frame animation, photo-to-pixel conversion and a built-in six-lesson drawing course that checks your drawing.
- **Cleaner and app check**: a storage cleaner that lists first and deletes only after you confirm, and an offline check of installed apps (where they came from, risky permissions). Nothing leaves the device.
- **Shipped and maintained**: 12 releases from 1.1 to 2.2.3 with in-app updates; the APK was cut from 27 MB to 17 MB.

**Tech:** Kotlin, Jetpack Compose (Material 3), `androidx.ink`, ML Kit Digital Ink Recognition, Media3 ExoPlayer, WorkManager, Coroutines, JUnit. About 23k lines, 7 unit test files. Min SDK 30, target SDK 36.

### Build it
Open the project in Android Studio, or use the Gradle wrapper: `gradlew assembleDebug` for a debug APK, `gradlew testDebugUnitTest` for the unit tests.
An optional `imza/guncelleme.properties` file (not in the repo) holds the signing password and the update server address. Without it the app builds with the debug key and the updater stays hidden.

### Technical details
- Pen+ is built on Android's `androidx.ink` stroke engine; recognition uses ML Kit Digital Ink, fully on-device.
- PPTX slides are parsed and drawn by the app itself (no external viewer).
- Pixel+ layers support duplicate, drag-to-reorder and opacity; the drawing course has an automatic "check my drawing" step.
- Optional weekly background scan (WorkManager) only sends a notification, it never deletes.
- In-app updates check a small self-hosted endpoint (hidden when no server is configured).
- Release builds are minified and shrunk, arm64-only.

### My role
I came up with the product, decided the features and the UI direction, tested every release on my own tablet and in the emulator, and reported the bugs. The code was written together with Claude Code (AI coding assistant) under my direction.

## Türkçe

**Hepsi bir arada Android tablet uygulaması: dosya yöneticisi, el yazısı defteri, tasarım tuvali ve piksel çizim stüdyosu; internetsiz çalışır.**

### Ne yapar
- **Dosyalar**: reklamsız dosya yöneticisi (kopyala, taşı, yeniden adlandır, geri alınabilir çöp kutusu, resim görüntüleyici, ses/video oynatıcı); PDF ve PowerPoint dosyalarını internetsiz açar.
- **Pen+**: kalemle el yazısı defteri; el yazısını cihazın kendisinde yazıya çevirir (buluta gitmez).
- **Creativity+ ve Pixel+**: serbest tasarım tuvali; katmanlı, kare animasyonlu, fotoğrafı piksele çeviren piksel çizim editörü ve çizimi kontrol eden 6 derslik çizim okulu.
- **Temizleyici ve uygulama denetimi**: önce listeler, onay olmadan silmez; kurulu uygulamaların nereden geldiğini ve riskli izinlerini çevrimdışı inceler. Hiçbir bilgi cihazdan çıkmaz.
- **Yayında ve bakımda**: 1.1'den 2.2.3'e 12 sürüm, uygulama içi güncelleme; APK boyutu 27 MB'tan 17 MB'a indi.

**Teknoloji:** Kotlin, Jetpack Compose, androidx.ink, ML Kit, Media3, WorkManager, Coroutines, JUnit. Yaklaşık 23 bin satır, 7 birim test dosyası.

**Derleme:** Android Studio ile açılır ya da `gradlew assembleDebug` (testler: `gradlew testDebugUnitTest`).

Görüntülerde üstte ana menü, altta Pixel+ editörü var (arayüz Türkçe).

### Benim rolüm
Ürün fikri, özellik ve arayüz kararları, her sürümün tablette ve emülatörde testi ve hata bildirimi bende. Kod, benim yönlendirmemle Claude Code (YZ kod asistanı) ile birlikte yazıldı.

## License
All rights reserved unless a license file is added. Bundled fonts are under the SIL Open Font License (see `app/src/main/assets/licenses`).
