# Dare World Radio 3.7.2 (Android)

**Originalni autor i vlasnik autorskih prava:** Darko Tadić – Dare ([https://t.me/Dare988](https://t.me/Dare988))  
**Verzija:** 3.7.2 (`versionCode = 30702`, usklađeno sa Windows verzijom `3.7.2`)  
**Minimalna verzija Androida:** Android 8.0 (API 26)  
**Ciljna verzija Androida:** Android 15 (API 35)  
**Kontakt administratora:** `dare.tadija@gmail.com`  
**Zvanična zajednica:** [Telegram grupa](https://t.me/+ytDHHPW48pRjMThk) | [WhatsApp grupa](https://chat.whatsapp.com/FrdnigqhG9f3KFZfP42CTi)  
**Licenca:** [GNU General Public License v3.0 only (`GPL-3.0-only`)](LICENSE) — pogledajte i [COPYRIGHT](COPYRIGHT) i [NOTICE](NOTICE)

Nezavisna Android verzija aplikacije **Dare World Radio**, razvijena u **Kotlin + Jetpack Compose + AndroidX Media3 + SQLite/FTS5** sa potpunom pristupačnošću za **TalkBack** i Bluetooth tastaturu, sinhronizovana sa [Windows repozitorijumom](https://github.com/daretadija-code/dare-world-radio).

## Novine u verziji 3.7.2

- **Pojednostavljeno dodavanje radio-stanica bez GitHub naloga (`Dodaj radio-stanicu`):** 6 jasnih polja sa TalkBack podrškom, automatskom proverom ispravnosti strima, prepoznavanjem kvaliteta (`MP3/AAC/bitrate`), proverom duplikata, preslušavanjem strima uživo pre slanja i jednim dugmetom **Pošalji predlog** (obaveštenje na `dare.tadija@gmail.com`).
- **Administratorsko brisanje/arhiviranje i vraćanje stanica iz zajedničkog kataloga:** dostupno isključivo autentifikovanom vlasniku projekta (`daretadija-code`) iz menija stanice i TalkBack prilagođenih radnji uz serversku proveru prava, sinhronizaciju sa Windows verzijom i vraćanje jednim klikom u novom administratorskom panelu sa 4 kartice (*Predlozi stanica, Prijave problema, Arhivirane stanice, Istorija izmena*).
- **Ispravka kataloga za Kulu (`63.163` stanice, identičan SHA-256 sa Windows verzijom):** uklonjene zastarele stanice *Radio Kulska Komuna* i *Radio Kula Medija (Q Radio)*; ostaje isključivo živo proverena **Klik FM Kula** (`https://radio.dukahosting.com:7046/`).

## Novine iz verzije 3.7.1

- **Nova sekcija „Naša zajednica“ (Telegram i WhatsApp grupe):**
  - Dodata pristupačna sekcija **Naša zajednica** u *Podešavanjima* (sa prečicom iz *O autoru*), namenjena svim korisnicima i ljubiteljima programa za praćenje novosti, ažuriranja, predlaganje stanica, prijavu grešaka i razmenu iskustava.
  - Direktno pridruživanje **✈️ Zvaničnoj Telegram grupi – Dare World Radio** (`https://t.me/+ytDHHPW48pRjMThk`) i **💬 Zvaničnoj WhatsApp grupi – Dare World Radio** (`https://chat.whatsapp.com/FrdnigqhG9f3KFZfP42CTi`) — automatski otvara Telegram/WhatsApp aplikaciju ako je instalirana, ili internet pregledač ako nije, uz potpunu **TalkBack** podršku i govornu potvrdu.
- **GNU GPL-3.0-only licenca i zaštita autorskih prava:** dodati `LICENSE`, `COPYRIGHT`, `NOTICE`, `.github/CODEOWNERS`, autorska zaglavlja u izvornom kodu i GitHub zaštita grane `main` i tagova.

## Novine iz verzije 3.7.0

- **Očišćen jedinstveni centralni katalog (`63.165` stanica, `234` države, `3.746` gradova — identičan SHA-256 sa Windows verzijom):** uklonjeno 159 potvrđenih duplikata (uključujući duplikate *OK Radija* u Srbiji), ispravljene 44 stanice (+ 77 novih stanica iz EX_YU_radio_stanice.7z) i proveren paket od 34 makedonske radio-stanice bez dodavanja neispravnih strimova.
- **Prijavljivanje problema sa radio-stanicama (`Prijavi problem sa stanicom`):** pristupačan dijalog iz kontekstnog menija i TalkBack prilagođenih radnji na svakoj stanici za svih 8 vrsta problema i predlaganje ispravki (naziv, grad, država, URL strima).
- **Centralni sistem prijava i zaštićeni administratorski pregled:** jedinstvena baza za Windows i Android sa ID-jem `DWR-REP-#`, obaveštenjima na `dare.tadija@gmail.com`, autentifikacijom vlasnika za odobravanje/izmenu/odbijanje/rešavanje prijava i trajnom istorijom obrade (`problem-reports-audit.json`) bez ugrađenih tajni u aplikaciji.
- **Kopiranje izmena verzija u sekciji „Šta je novo“:** dugmad **„Kopiraj šta je novo“**, **„Kopiraj istoriju svih verzija“** i kopiranje pojedinačnih odeljaka uz TalkBack potvrdu **„Sadržaj je uspešno kopiran.“**.

## Postojeće ključne funkcionalnosti (sačuvane iz 2.6.1 – 3.6.0)

- Bit-veran 32-bit float PCM 10-pojasni ekvilajzer (radi na svim Android telefonima uključujući Samsung Galaxy A55, zvučnik, slušalice i Bluetooth), pouzdan automatski nastavak posle telefonskog poziva, pouzdano automatsko ažuriranje preko direktnog `update-manifest.json` sa HTTP `Range` nastavkom, automatsko pokretanje poslednje stanice, masovno dodavanje omiljenih, TalkBack-safe swipe navigacija, ICY izvođač/pesma, pronalaženje strima sa web-stranice i deljenje stanica (`dareworldradio://`).

## Automatsko kompajliranje, testiranje, potpisivanje i objavljivanje (GitHub Actions)

Workflow [`.github/workflows/android-ci-release.yml`](.github/workflows/android-ci-release.yml) automatski proverava paritet `version.json`, SHA-256 integritet kataloga, pokreće sve JVM jedinične testove (`testDebugUnitTest`), Android Lint (`lintDebug`), potpisuje Release APK trajnim ključem iz GitHub Secrets, testira instalaciju, nadogradnju i TalkBack na Android emulatoru i objavljuje zvanično GitHub izdanje.

---

## Autorska prava, licenca i zaštita zvaničnog projekta

- **Originalni autor i vlasnik autorskih prava:** **Darko Tadić – Dare** (`Copyright © 2026 Darko Tadić – Dare`).
- **Licenca:** Slobodan softver otvorenog koda pod **GNU General Public License v3.0 only (`GPL-3.0-only`)**. Pogledajte [LICENSE](LICENSE), [COPYRIGHT](COPYRIGHT) i [NOTICE](NOTICE).
- **Obaveze za izvedene verzije:** Svaka izmenjena ili izvedena verzija koja se distribuira mora ostati pod `GPL-3.0-only` licencom sa dostupnim punim izvornim kodom, jasno označiti sve izmene i **ne sme uklanjati postojeća autorska obaveštenja** (`Darko Tadić – Dare`).
- **Zaštita zvaničnog repozitorijuma i naziva:** Samo originalni autor i vlasnik repozitorijuma (`@daretadija-code`) odobrava izmene na zvaničnoj grani `main` i objavljuje zvanične verzije aplikacije **Dare World Radio**. Nezvanični forkovi ili izmene ne smeju se predstavljati kao zvanična verzija.
