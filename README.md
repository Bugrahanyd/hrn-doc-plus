# HRN DOC+

An all-in-one Android tablet app: file manager, handwriting notebook, design canvas and a pixel-art studio, in a single offline-first app.
Native Kotlin + Jetpack Compose, about 23k lines, with JVM unit tests.

> Built with Claude Code assistance. / Claude Code yardımıyla geliştirildi.

![HRN DOC+ side panel](docs/hrndoc-panel.webp)
![Pixel+ canvas with layers and palette](docs/hrndoc-pixel.webp)
<!-- Ekran görüntüsü: docs/ klasörüne koyup bu satırı güncelle. -->

## English

### What it does
- **Files**: ad-free file manager (browse, copy/move, rename, trash with restore, full-screen image viewer, audio/video player).
- **Pen+**: handwriting notebook on Android's `androidx.ink` stroke engine; on-device handwriting-to-text with ML Kit Digital Ink (no cloud).
- **Creativity+**: free-form design canvas (shapes, text, layers).
- **Pixel+**: pixel-art editor with layers (duplicate, drag-to-reorder, opacity), frame animation, photo-to-pixel conversion and a built-in six-lesson drawing course with an automatic "check my drawing" step.
- **Cleaner**: storage cleaner that always lists first and deletes only after confirmation; optional weekly background scan (WorkManager) that only notifies.
- **Document viewer**: opens PDF and PowerPoint (PPTX) files offline; PPTX slides are parsed and drawn by the app itself.
- **App audit**: offline check of installed apps (install source, risky permissions) and APK files on the device. Nothing leaves the device.
- **In-app updates**: checks a small self-hosted update endpoint (hidden when no server is configured).

### Tech
Kotlin, Jetpack Compose (Material 3), `androidx.ink`, ML Kit Digital Ink Recognition, Media3 ExoPlayer, WorkManager, Coroutines, JUnit. Min SDK 30, target SDK 36. Release builds are minified and shrunk, arm64-only.

### Build
Open the project in Android Studio, or use the Gradle wrapper (`assembleDebug` for a debug APK, `testDebugUnitTest` for the unit tests).
An optional `imza/guncelleme.properties` file (not in the repo) holds the signing password and the update server address. Without it the app builds with the debug key and the updater stays hidden.

### My role
I came up with the product, decided the features and the UI direction, tested every release on my own tablet and in the emulator, and reported the bugs. The code was written together with Claude Code (AI coding assistant) under my direction.

## Türkçe

### Ne yapar
- **Dosyalar**: reklamsız dosya yöneticisi (gezinme, kopyala/taşı, yeniden adlandır, geri alınabilir çöp kutusu, tam ekran resim görüntüleyici, ses/video oynatıcı).
- **Pen+**: `androidx.ink` tabanlı el yazısı defteri; el yazısını cihazda yazıya çevirir (ML Kit, internet gerekmez).
- **Creativity+**: serbest tasarım tuvali (şekil, yazı, katman).
- **Pixel+**: katmanlı piksel çizim editörü, kare animasyonu, fotoğraftan piksele çevirme ve "Kontrol et" adımlı 6 derslik çizim okulu.
- **Temizleyici**: önce listeler, onay olmadan silmez; isteğe bağlı haftalık tarama yalnız bildirim atar.
- **Belge görüntüleyici**: PDF ve PowerPoint (PPTX) dosyalarını internetsiz açar; PPTX slaytlarını uygulama kendisi çözüp çizer.
- **Uygulama denetimi**: kurulu uygulamaların yükleme kaynağını, riskli izinlerini ve cihazdaki APK dosyalarını çevrimdışı inceler; hiçbir bilgi dışarı gitmez.
- **Uygulama içi güncelleme**: sunucu ayarlı değilse gizlenir.

### Teknoloji
Kotlin, Jetpack Compose, androidx.ink, ML Kit, Media3, WorkManager, Coroutines, JUnit.

### Benim rolüm
Ürün fikri, özellik ve arayüz kararları, her sürümün tablette ve emülatörde testi ve hata bildirimi bende. Kod, benim yönlendirmemle Claude Code (YZ kod asistanı) ile birlikte yazıldı.

## License
All rights reserved unless a license file is added. Bundled fonts are under the SIL Open Font License (see `app/src/main/assets/licenses`).
