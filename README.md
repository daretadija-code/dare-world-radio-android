# Dare World Radio 3.7.0 (Android)

**Autor:** Darko Tadić ([https://t.me/Dare988](https://t.me/Dare988))  
**Verzija:** 3.7.0 (`versionCode = 30700`, usklađeno sa Windows verzijom `3.7.0`)  
**Minimalna verzija Androida:** Android 8.0 (API 26)  
**Ciljna verzija Androida:** Android 15 (API 35)  
**Kontakt administratora:** `dare.tadija@gmail.com`  
**Licenca:** Besplatna aplikacija za ličnu i nekomercijalnu upotrebu (bez registracije i reklama)

Nezavisna Android verzija aplikacije **Dare World Radio**, razvijena u **Kotlin + Jetpack Compose + AndroidX Media3 + SQLite/FTS5** sa potpunom pristupačnošću za **TalkBack** i Bluetooth tastaturu, sinhronizovana sa [Windows repozitorijumom](https://github.com/daretadija-code/dare-world-radio).

## Novine u verziji 3.7.0

- **Očišćen jedinstveni centralni katalog (`63.165` stanica, `234` države, `3.746` gradova — identičan SHA-256 sa Windows verzijom):** uklonjeno 159 potvrđenih duplikata (uključujući duplikate *OK Radija* u Srbiji), ispravljene 44 stanice (+ 77 novih stanica iz EX_YU_radio_stanice.7z) i proveren paket od 34 makedonske radio-stanice bez dodavanja neispravnih strimova.
- **Prijavljivanje problema sa radio-stanicama (`Prijavi problem sa stanicom`):** pristupačan dijalog iz kontekstnog menija i TalkBack prilagođenih radnji na svakoj stanici za svih 8 vrsta problema i predlaganje ispravki (naziv, grad, država, URL strima).
- **Centralni sistem prijava i zaštićeni administratorski pregled:** jedinstvena baza za Windows i Android sa ID-jem `DWR-REP-#`, obaveštenjima na `dare.tadija@gmail.com`, autentifikacijom vlasnika za odobravanje/izmenu/odbijanje/rešavanje prijava i trajnom istorijom obrade (`problem-reports-audit.json`) bez ugrađenih tajni u aplikaciji.
- **Kopiranje izmena verzija u sekciji „Šta je novo“:** dugmad **„Kopiraj šta je novo“**, **„Kopiraj istoriju svih verzija“** i kopiranje pojedinačnih odeljaka uz TalkBack potvrdu **„Sadržaj je uspešno kopiran.“**.

## Postojeće ključne funkcionalnosti (sačuvane iz 2.6.1 – 3.6.0)

- Bit-veran 32-bit float PCM 10-pojasni ekvilajzer (radi na svim Android telefonima uključujući Samsung Galaxy A55, zvučnik, slušalice i Bluetooth), pouzdan automatski nastavak posle telefonskog poziva, pouzdano automatsko ažuriranje preko direktnog `update-manifest.json` sa HTTP `Range` nastavkom, automatsko pokretanje poslednje stanice, masovno dodavanje omiljenih, TalkBack-safe swipe navigacija, ICY izvođač/pesma, pronalaženje strima sa web-stranice i deljenje stanica (`dareworldradio://`).

## Automatsko kompajliranje, testiranje, potpisivanje i objavljivanje (GitHub Actions)

Workflow [`.github/workflows/android-ci-release.yml`](.github/workflows/android-ci-release.yml) automatski proverava paritet `version.json`, SHA-256 integritet kataloga, pokreće sve JVM jedinične testove (`testDebugUnitTest`), Android Lint (`lintDebug`), potpisuje Release APK trajnim ključem iz GitHub Secrets, testira instalaciju, nadogradnju i TalkBack na Android emulatoru i objavljuje zvanično GitHub izdanje.
