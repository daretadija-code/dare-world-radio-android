# AGENTS.md — Dare World Radio (Android)

## Namena projekta
- **Dare World Radio (Android)** je Android aplikacija za slušanje internet radio stanica.
- Projekat obuhvata: reprodukciju, centralni katalog, omiljene, istoriju, snimanje, alarme, ažuriranje APK-a, pristupačnost (TalkBack), lokalizaciju i deljenje/prijavu stanica.

## Vlasnik i granice odgovornosti
- **Autor i vlasnik:** Darko Tadić (GitHub: `daretadija-code`).
- Svi repozitorijumi/projekti ostaju u vlasništvu naloga `daretadija-code`; ne prebacivati na druge naloge.
- Ne menjati licencu, copyright i NOTICE zaglavlja bez izričitog odobrenja.
- Ne objavljivati tajne (lozinke, API ključeve, tokene, keystore/Base64/PASSWORD vrednosti).

## Tehnologije (postojeći projekat — ne menjati bez odobrenja)
- **Jezik:** Kotlin.
- **Build:** Gradle Kotlin DSL, Android Gradle Plugin, version catalog (`gradle/libs.versions.toml`).
- **UI:** Jetpack Compose + Material 3.
- **AndroidX:** Core KTX, SplashScreen, Lifecycle/ViewModel, Activity Compose, DataStore Preferences, WorkManager.
- **Media:** AndroidX Media3 (ExoPlayer, HLS, MediaSession).
- **Slike:** Coil Compose.
- **Asinhrono:** Kotlin Coroutines (+ Guava).
- **Podaci:** SQLite/FTS5 katalog (bundled assets), JSON, SharedPreferences/DataStore (postojeći slojevi).
- **Testovi:** JUnit, coroutines-test, org.json; instrumented: AndroidX Test/Espresso/Compose UI test.
- **SDK/Java:** minSdk 26, target/compile 35, Java/Kotlin 17 (iz postojećeg projekta).

> Napomena: Za *nove* Android projekte standard je Kotlin + Android SDK (po glavnim uputstvima). Ovaj postojeći projekat zadržava postojeći stack/konfiguraciju dok vlasnik ne odobri migraciju.

## Struktura repozitorijuma (ključni delovi)
- `app/` — glavni Android modul
  - `src/main/java/com/dareworldradio/android/` — `data/`, `domain/`, `player/`, `recording/`, `alarm/`, `ui/`, `MainActivity.kt`, `DareRadioApp.kt`
  - `src/main/res/` — string resursi (više jezika), teme, xml, ikonice
  - `src/main/assets/catalog/` — bundled katalog/manifest
  - `src/test/` i `src/androidTest/` — testovi
- `build.gradle.kts`, `settings.gradle.kts`, `app/build.gradle.kts` — build konfiguracija
- `version.json` — centralni izvor verzije (version/versionCode/appId/SDK polja)
- `.github/workflows/android-ci-release.yml` — CI/release workflow
- `COPYRIGHT`, `LICENSE`, `NOTICE`, `README.md`

## Arhitektonska pravila
- Poštovati postojeću strukturu paketa/slojeva: `data`, `domain`, `player`, `recording`, `alarm`, `ui`.
- Poslovnu logiku držati van Compose UI kompozabli gde je to već postojeći obrazac (ViewModel/repository/service).
- Ne mešati ovaj projekat sa Windows repozitorijumom (`dare-world-radio`).
- Ne uvoditi nepotrebne biblioteke, velike refaktore ili promene arhitekture bez opravdanog razloga i odobrenja.

## Pristupačnost (obavezno)
- Očuvati punu pristupačnost za **TalkBack** i Bluetooth tastaturu.
- Ne žrtvovati pristupačnost radi vizuelnog izgleda.
- Sve nove UI kontrole moraju imati semantiku (role/name/state), dovoljno velik touch target (48dp gde je primenjivo), jasan fokus i ispravan redosled.
- Poštovati plural/locale pravila i da tekstovi prate jezik aplikacije (ne hardkodovati srpski u engleskom toku).
- Pre objave proveriti bar: TalkBack čitanje ključnih ekrana, plejera, dijaloga, podešavanja, snimanja i prebacivanje jezika.

## Pravila za izmene
- Pre izmene analizirati zahtev i postojeći kod; ne pretpostavljati tehnologije.
- Sačuvati postojeće funkcionalnosti koje rade (plejer, favoriti, snimanje, alarm, update, pristupačnost, lokalizacija).
- Praviti male, ciljane izmene; bez uklanjanja opcija bez odobrenja.
- Za bugfix/feature dodati ili ažurirati testove kada je moguće.
- Ne dirati `LICENSE`, `COPYRIGHT`, `NOTICE` bez odobrenja.

## Verzije i release
- Centralni izvor verzije: `version.json`; `app/build.gradle.kts` čita vrednosti iz njega.
- `applicationId` mora ostati `com.dareworldradio.android`.
- Za svako izdanje povećati `androidVersionCode` i uskladiti `version`/tag/manifest/SHA256.
- Pre release-a proveriti SHA-256 bundled kataloga (`catalog-manifest.json` ↔ `catalog.db.bin`).
- Potpisivanje ide preko GitHub Secrets/bezbednog okruženja; ne čuvati keystore tajne u repou.

## Testiranje (pre objave)
- Pokrenuti dostupne automatske testove: `gradle testDebugUnitTest` (i lint gde je primenjivo).
- Ne prijavljivati neuspešan test kao uspešan.
- Ako nešto nije moguće testirati u okruženju (npr. pravi Android uređaj/TalkBack/Bluetooth/instalacija APK), jasno navesti šta nije testirano i zašto.

## GitHub/objavljivanje
- Repo: `https://github.com/daretadija-code/dare-world-radio-android` (branch `main`).
- Dokumentacione izmene (AGENTS/README/uputstva) mogu se objaviti nakon provere da ne utiču na kod.
- **Stabilno izdanje aplikacije (GitHub Release/APK)** se objavljuje tek nakon izričite potvrde vlasnika, uz izveštaj: šta urađeno, izmenjeni fajlovi, testovi, verzija, rizici, plan objave.
