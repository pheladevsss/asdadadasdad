# OE Emre Player

Yerel müzik çalar (Kotlin + Jetpack Compose + Media3).

## APK nasıl alınır
**GitHub (PC gerekmez):** Zip'i önce AÇ. Klasörün İÇİNDEKİLERİ (app, build.gradle.kts, settings.gradle.kts, gradle.properties, gradle, .github) repo köküne yükle.
Actions > Build APK > Run workflow. Bitince "OE-Emre-Player-apk" artifact'ını indir.
`.github` klasörü yüklenmezse: Add file > Create new file > `.github/workflows/build.yml` yaz ve içeriği yapıştır.

**Android Studio:** Klasörü aç, Build > Build APK(s).

**Not:** Workflow, `settings.gradle.kts` dosyasını repo kökünde ya da alt klasörde otomatik bulur. Yine de `.github` klasörü repo KÖKÜNDE olmalı, yoksa Actions çalışmaz.
