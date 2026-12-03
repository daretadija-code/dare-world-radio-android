# Dare World Radio 2.6.1 (Android)

**Autor:** Darko Tadić  
**Verzija:** 2.6.1 (`versionCode = 20601`)  
**Minimalna verzija Androida:** Android 8.0 (API 26)  
**Ciljna verzija Androida:** Android 15 (API 35)  
**Licenca:** Besplatna aplikacija za ličnu i nekomercijalnu upotrebu (bez registracije i reklama)

Nezavisna Android verzija aplikacije **Dare World Radio**, razvijena u **Kotlin + Jetpack Compose + AndroidX Media3 + SQLite/FTS5** sa potpunom pristupačnošću za **TalkBack** i Bluetooth tastaturu.

## Funkcionalnosti

- **Kompletan svetski katalog (65.377 stanica):** 7 kontinenata, 234 države, 3.877 gradova, žanrovi, kategorije, Ex-YU filter, logotipi stanica i SHA-256 verifikovan kompresovani offline katalog (`catalog.db.gz`).
- **Brza FTS5 pretraga:** ćirilica/latinica/bez dijakritika po svim poljima, nazivu, državi, gradu i žanru.
- **Media3 radio-plejer:** pozadinska reprodukcija, notifikacija i zaključani ekran, Bluetooth kontrole, `.pls`/`.m3u`/`.asx`/`.xspf` i HLS podrška, ICY *Now Playing* metapodaci, automatski reconnect i Sleep Timer.
- **Omiljene, kategorije, Moje stanice i Istorija:** odvojena `user_data.db` baza, ručno dodavanje stanica, više kategorija omiljenih i JSON izvoz/uvoz preko zajedničkog `station_uuid` identifikatora.
- **Pristupačnost i lokalizacija:** TalkBack semantika, prilagođene radnje na karticama, 48 dp+ mete, Visoki kontrast, skaliranje teksta (100%–150%), srpski (latinica i ćirilica) i engleski jezik.

## Automatsko kompajliranje, potpisivanje i objavljivanje (GitHub Actions)

Workflow [`.github/workflows/android-ci-release.yml`](.github/workflows/android-ci-release.yml) automatski:
1. Priprema **JDK 17**, **Android SDK (API 35)** i **Gradle 8.11.1**.
2. Verifikuje SHA-256 integritet kataloga (`catalog.db.gz` i `catalog.db`).
3. Pokreće sve jedinične testove (`testDebugUnitTest`) i Android Lint (`lintDebug`).
4. Potpisuje release APK trajnim ključem iz **GitHub Secrets** (`DWR_KEYSTORE_BASE64`, `DWR_KEYSTORE_PASSWORD`, `DWR_KEY_ALIAS`, `DWR_KEY_PASSWORD`) i proverava potpis pomoću `apksigner verify`.
5. Objavljuje stabilno GitHub izdanje sa APK fajlom, `SHA256SUMS.txt`, `catalog.db.gz` i `catalog-manifest.json` pri svakom novom `v*` tagu.

Praktična lista testova na pravom telefonu nalazi se u [docs/TALKBACK_TEST_CHECKLIST.md](docs/TALKBACK_TEST_CHECKLIST.md).
