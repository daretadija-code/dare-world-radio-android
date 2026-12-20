# Dare World Radio 3.8.7 (Android)

**Originalni autor i vlasnik autorskih prava:** Darko Tadić – Dare ([https://t.me/Dare988](https://t.me/Dare988))  
**Verzija:** 3.8.7 (`versionCode = 30807`, završno ažuriranje za decembar 2026. usklađeno sa Windows verzijom 3.8.7)  
**Minimalna verzija Androida:** Android 8.0 (API 26)  
**Ciljna verzija Androida:** Android 15 (API 35)  
**Kontakt administratora:** `dare.tadija@gmail.com`  
**Zvanična zajednica:** [Telegram grupa](https://t.me/+ytDHHPW48pRjMThk) | [WhatsApp grupa](https://chat.whatsapp.com/FrdnigqhG9f3KFZfP42CTi)  
**Licenca:** [GNU General Public License v3.0 only (`GPL-3.0-only`)](LICENSE) — pogledajte i [COPYRIGHT](COPYRIGHT) i [NOTICE](NOTICE)

Nezavisna Android verzija aplikacije **Dare World Radio**, razvijena u **Kotlin + Jetpack Compose + AndroidX Media3 + SQLite/FTS5** sa potpunom pristupačnošću za **TalkBack** i Bluetooth tastaturu, sinhronizovana sa [Windows repozitorijumom](https://github.com/daretadija-code/dare-world-radio).

## Novine u verziji 3.8.6 / What's new in 3.8.6

- **Bezbedna početna jačina zvuka / Safe Playback Start Volume:** rešen problem preglasnog pokretanja pojedinih stanica (nasumične stanice, Resavski radio) uvođenjem bezbednog podrazumevanog nivoa reprodukcije (75%) i mekog fade-in pojačavanja bez menjanja sistemske jačine zvuka.
- **Moji snimci – Opcije i formati / My Recordings Options & Formats:** pristupačan meni **Opcije** (Reprodukuj, Preimenuj, Sačuvaj preko Android SAF, Podeli preko Sharesheet-a, Postavi kao melodiju zvona, Obriši) + formati MP3/AAC/OGG/WAV i kvalitet 64/128/192/320 kbps (podrazumevano 128 kbps).
- **Popravka snimanja / Verified Recording:** ugrađen status `CONNECTING` i stvarna provera primljenih audio-podataka (>= 512 B) pre objave početka snimanja.
- **Pouzdaniji automatski updater na starijim telefonima (API 26+):** preuzimanje APK-a u `filesDir/updates`, kompatibilnost potpisa na Androidu 8–11 i eksplicitne `FileProvider` dozvole.
- **Jezik aplikacije i Samsung Android 13–17 podrška / Language & Default English:** sinhronizacija sa Android `LocaleManager.setApplicationLocales`, `MainActivity.attachBaseContext` i engleski (`en`) kao podrazumevani/rezervni jezik.
- **Proširen EX-YU katalog (`63.139` stanica):** 43 nove uživo proverene EX-YU stanice, popravljen BH Radio 1, potvrđen Radio Klik FM Kula, objedinjena Radio Čaršija Sarajevo, plus osnova za Radio mreže i Cloud sinhronizaciju favorita.

## Novine u verziji 3.8.5 / What's new in 3.8.5

- **Automatski jezik prema telefonu / Automatic phone language:** pri prvom pokretanju aplikacija prikazuje ceo interfejs na jeziku Android telefona. Ako jezik telefona nije podržan, koristi se **engleski** (srpski se više ne nameće automatski). On first launch the whole UI follows the phone language; **English** is the fallback.
- **15 jezika / 15 languages:** English, Srpski (latinica), Српски (ћирилица), Hrvatski, Bosanski, Македонски, Slovenščina, Deutsch, Français, Español, Italiano, Português, Русский, Polski, Türkçe.
- **Podešavanja → Jezik aplikacije / Settings → App language:** opcija *Automatski (jezik telefona)* je podrazumevana; ručno izabran jezik ima prednost i ostaje sačuvan nakon ponovnog pokretanja, ažuriranja i restarta telefona. Na Androidu 13+ podržan je i sistemski izbor jezika aplikacije (`locales_config.xml`).
- **Bez zaostalog srpskog teksta u engleskoj verziji:** provera strima, administratorske poruke, množina (CLDR pravila za svih 15 jezika), nazivi Ex-YU država, obaveštenja snimanja, alarma i ažuriranja prate jezik aplikacije. Nazivi radio-stanica, adrese i nazivi emisija se ne prevode.
- **TalkBack:** svi prevodi uključuju opise za čitač ekrana; nazivi jezika se izgovaraju odgovarajućim glasom (`LocaleSpan`), a izbor jezika je pristupačna grupa radio-dugmadi sa stanjem *izabrano/nije izabrano*.

## Novine u verziji 3.8.4

- **Unapređen mobilni plejer i Now Playing ekran:** uvećano dugme za reprodukciju/zaustavljanje (`52dp` u mini plejeru, `56dp` u Now Playing prikazu), prikaz logotipa stanice sa neutralnom Dare World Radio zamenskom grafikom i diskretni animirani audio-ekvilajzer (`AudioEqualizerBars`) koji se može isključiti u *Podešavanja → Pristupačnost* i automatski poštuje sistemsko smanjenje kretanja bez opterećenja baterije ili čitača ekrana.
- **Moderan ekran O aplikaciji i jedinstven vizuelni identitet:** kartica *O aplikaciji* sa Dare World Radio logotipom, podrška za **Tamnu**, **Svetlu**, **Sistemsku** i **Visoki kontrast** temu, usklađena sa Windows 3.8.4 verzijom.
- **Bezbedno ažuriranje bez gubitka podataka:** `versionCode = 30804` uz očuvan `applicationId` (`com.dareworldradio.android`) i stalno potpisivanje kako bi svi postojeći favoriti, podešavanja i snimci ostali netaknuti.

## Novine u verziji 3.8.3

- **Potpuno nov vizuelni identitet i nove profesionalne ikonice (usklađene sa Windows verzijom):** izrađena nova ikonica **Dare World Radio** sa simbolom radio-predajnika, globusa i radio-talasa u kompletnom **Android Adaptive Icon** formatu (`ic_launcher_foreground`, `ic_launcher_background`, `ic_launcher_monochrome` za Android 13+ tematske ikonice) i svim `mipmap` gustinama (`mdpi`–`xxxhdpi`), plus usklađen ekran pokretanja (`Theme.DareWorldRadio.Starting`).
- **Usklađen moderan interfejs i 100% očuvana TalkBack pristupačnost:** nove **Midnight Broadcast** (tamna) i **Daylight Broadcast** (svetla) Material 3 palete usklađene sa Windows 3.8.3 verzijom, brendirana gornja traka, zaobljene kartice stanica i unapređena traka plejera (`MiniPlayerBar`), uz strogo očuvanje režima visokog kontrasta i svih TalkBack semantičkih opisa i 48dp+ ciljeva dodira.
- **Bezbedno ažuriranje bez deinstalacije:** uvećan `versionCode` na `30803` uz očuvan `applicationId` (`com.dareworldradio.android`) i stalno potpisivanje kako bi postojeći korisnici sačuvali sve omiljene stanice, podešavanja i snimke.

## Novine u verziji 3.8.2

- **Svih 7 zvaničnih Radio Aktual kanala (`radioaktual.svet24.si`):** dodati **Radio Aktual Galama - Fešta**, **Radio Aktual Nostalgija**, **Radio Aktual Obala** i **Radio Aktual Studio D**, nadograđen **Radio Aktual Kum** na zvanični HTTPS strim (`https://live.radio.si/AktualK`) i potvrđeni **Radio Aktual** i **Radio Aktual Dalmacija**.
- **Ponovo potvrđena sva 4 zvanična MRT makedonska kanala (`play.mrt.com.mk/live/47–50`):** **Makedonsko Radio 1 - Radio Skopje**, **Makedonsko Radio 2**, **Makedonsko Radio 3** i **Makedonsko Radio Sat** bez duplikata i bez mešanja kanala.
- **Proširen jedinstveni centralni katalog `3.8.2` (`63.097` stanica, `232` države, `3.889` gradova — identičan SHA-256 sa Windows verzijom):** dodate **21** nove uživo proverene EX-YU stanice.
- **Trajno očuvanje omiljenih stanica sa automatskim ažuriranjem URL-ova preko stabilnog ID-ja (`station_uuid`):** nakon pokretanja i ažuriranja kataloga favoriti automatski dobijaju nove URL adrese i rezervne strimove, a stanice koje više nisu u katalogu ostaju sačuvane uz jasno TalkBack obaveštenje.
- **Direktna Android sekcija Snimci i otpornije snimanje u pozadini:** dugme **Snimci** u gornjoj traci dostupno jednim dodirom sa svakog ekrana, uz periodično upisivanje na disk (`5 s`), kontrolisano ponovno povezivanje pri prekidu mreže (do 3 pokušaja sa sinhronizacijom audio-frejmova) i zaštitu od oštećenih/praznih audio-datoteka.

## Novine u verziji 3.8.1

- **Više alternativnih strimova (`Primarni → Rezervni 1 → Rezervni 2`):** kontrolisano automatsko prebacivanje bez beskonačnih petlji i duple reprodukcije za **BN Radio Bijeljina**, **Kalman Radio**, **Makedonsko Radio 1/2/3/Sat**, **Radio Beograd 1/2/3/202**, **HRT HR 1/2/3**, **Radio Klik FM Kula** i **Radio Kameleon Tuzla**.
- **Prikaz stvarnih audio-parametara uživo:** plejer očitava stvarne Media3 `Tracks` podatke (**kodek, bitrate, frekvencija uzorkovanja u kHz, Stereo/Mono, tip strima, aktivni dekoder i oznaka rezervnog strima**) bez izmišljenih vrednosti, potpuno pristupačno za **TalkBack**.
- **Normalizacija jačine zvuka (ALC) bez klipinga i izobličenja:** ugrađeno blago RMS automatsko ujednačavanje jačine zvuka sa *noise-gate* zaštitom i `tanh` soft-clip limiterom unutar 32-bitnog float PCM DSP procesora (`RadioAudioDspProcessor`), dosledno na svim Android 8.0–15 uređajima bez povećanja veličine APK-a.
- **Unapređena podrška za audio-kodeke i bezbedan OTA rollback kataloga:** `DefaultExtractorsFactory` za MP3, AAC, AAC+, HE-AAC, OGG Vorbis, Opus, FLAC, WAV i HLS; nezavisno ažuriranje kataloga sada pravi lokalnu `.bak` rezervnu kopiju, proverava `PRAGMA quick_check` integritet i automatski vraća prethodnu verziju u slučaju greške.
- **Jedinstveni revidirani centralni katalog 3.8.1 (`63.076` stanica, `232` države, `3.887` gradova — identičan SHA-256 sa Windows verzijom):** dubinski provereno svih `1.693` EX-YU stanica, dodat **Radio Danilovgrad** i proverene regionalne stanice, popravljeno `7` neispravnih strimova, dodato `24` rezervna strima i obogaćeno `473` zapisa.

## Novine u verziji 3.8.0

- **Ojačana Media3/ExoPlayer reprodukcija i dugotrajno slušanje:** prilagođen `DefaultHttpDataSource` (cross-protocol preusmeravanja, `15 s`/`20 s` timeout, ICY zaglavlja), 4 pokušaja pri mrežnim greškama, ručno praćenje HTTP↔HTTPS preusmeravanja u `PlaylistStreamResolver`, detekcija zaglavljenog baferovanja (`22 s`), oporavak pri iznenadnom prekidu živog strima (`STATE_ENDED`) i automatsko ponovno povezivanje pri povratku mreže (`ConnectivityManager`).
- **Unapređen PLS i TXT uvoz sa TalkBack pregledom pre uvoza:** ispravljen redosled prepoznavanja PLS/TXT/JSON formata, podrška za PLS unutar `.txt` datoteka, UTF-16/UTF-8/Windows-1250 kodiranja, razne TXT strukture i pristupačan dijalog za izbor stanica i proveru duplikata pre uvoza.
- **Jedinstveni revidirani centralni katalog 3.8.0 (`63.081` stanica, `232` države, `3.891` grad — identičan SHA-256 sa Windows verzijom):** provereno svih `1.782` EX-YU stanica (`1.616` aktivnih strimova), popravljeno `25` strimova (uključujući **Radio Klik FM Kula** na zvanični strim `https://radio.dukahosting.com:7046/stream` i **HRT HR 1 / HR 2**), uklonjeno `64` duplikata i `97` neispravnih adresa, dodato `79` novih proverenih regionalnih stanica i dopunjeno `266` gradova.
- **Popravljena pretraga gradova, država i stanica:** podržava pretragu bez kvačica (`Kula`, `Cacak = Čačak`, `Nis = Niš`, `Banja Luka`, `Novi Sad`, `Podgorica`), lokalizovane nazive država (`Srbija`, `Hrvatska`, `BiH`), tačno rangiranje i do `2.000` gradova u listi.
- **Nova 14. kartica u podešavanjima — „Statistika preuzimanja i ažuriranja“:** povezana sa oba GitHub repozitorijuma (Windows i Android), sa ukupnom statistikom, razvrstanim Windows i Android preuzimanjima, statistikom ažuriranja, poređenjem verzija, kompletnom istorijom svih izdanja od v1.0 do `3.8.0+`, dugmetom **Osveži statistiku**, 6-časovnim keširanjem i offline prikazom, potpuno pristupačno za **TalkBack**.

## Novine iz verzije 3.7.3

- **Kompletan sistem snimanja bez vremenskog ograničenja (*Podešavanja → Snimanje i snimci*):** snimanje cele emisije u jednom fajlu (sa opcionim nazivom) i automatsko razdvajanje po pesmama na osnovu ICY metapodataka (izvođač i naziv pesme), izbor formata (`AUTO / MP3 / AAC / OGG`) i kvaliteta, izbor foldera, ručno **Pokreni / Pauziraj / Nastavi / Zaustavi** i zaštita od punog skladišta.
- **Napredno zakazivanje snimanja:** više zakazanih snimanja sa izborom datuma, vremena početka (npr. `07:00`), bilo koje stanice, načina snimanja i opcionog trajanja/vremena završetka ili snimanja bez ograničenja, uz pregled, izmenu, otkazivanje i pouzdano buđenje pri zaključanom ekranu (`AlarmManager.setAlarmClock` + `WakeLock`).
- **Pregled snimaka i nezavisni plejer sa premotavanjem:** reprodukcija, preimenovanje i brisanje snimaka, klizač za poziciju, premotavanje `-10 s / +10 s` i prikaz trenutnog i ukupnog trajanja, potpuno nezavisno od radio-strima uživo.
- **Navigacija kroz kompletan katalog bez granice od 50 stanica:** dugmad *Prethodna* i *Sledeća stanica* (i Bluetooth / zaključani ekran) sada neprimetno prelaze `49 → 50 → 51 → 52 → ... → 63.163 → 1` poštujući izabranu državu, grad, kategoriju ili favorite.
- **Ekvilajzer — „Resetuj podešavanja“ i potpuna TalkBack pristupačnost:** jednim pritiskom vraća sva podešavanja ekvilajzera na fabričke vrednosti uz jasne TalkBack opise i najave.

## Novine iz verzije 3.7.2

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
