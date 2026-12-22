# Politika privatnosti – Dare World Radio (Android)

**Poslednje ažuriranje:** 22. decembar 2026.  
**Naziv aplikacije:** Dare World Radio (Android)  
**Identifikator paketa:** `com.dareworldradio.android`  
**Autor i programer:** Darko Tadić  
**Kontakt e-pošta:** [dare.tadija@gmail.com](mailto:dare.tadija@gmail.com)  
**Repozitorijum izvornog koda:** [https://github.com/daretadija-code/dare-world-radio-android](https://github.com/daretadija-code/dare-world-radio-android)  
**Licenca:** GNU General Public License v3.0 (`GPL-3.0-only`)

---

## 1. Pregled

**Dare World Radio** je besplatna aplikacija otvorenog koda za slušanje internet radija na Android uređajima, čiji je autor **Darko Tadić**. Vaša privatnost nam je izuzetno važna. Ova Politika privatnosti objašnjava koje podatke Android aplikacija Dare World Radio obrađuje, kako se oni čuvaju, sa kojim servisima trećih strana aplikacija komunicira, koje dozvole traži i koja su vaša prava kao korisnika.

**Ukratko:**
- **Bez prikupljanja ličnih podataka:** Ne prikupljamo, ne prodajemo, ne iznajmljujemo i ne delimo vaše lične podatke.
- **Bez reklama i praćenja:** Aplikacija ne sadrži **nikakve reklamne SDK-ove**, **analitiku**, **alate za praćenje padova (crash tracking)** niti profilisanje korisnika.
- **Bez obaveznog naloga:** Za slušanje radio-stanica, čuvanje omiljenih stanica, snimanje emisija i korišćenje alarma nije potreban nikakav nalog niti prijava.
- **Lokalno čuvanje podataka:** Vaša podešavanja, omiljene stanice, prilagođene stanice, istorija slušanja i audio-snimci ostaju isključivo na vašem uređaju.

---

## 2. Podaci koje aplikacija obrađuje i čuva

### 2.1 Lični podaci
Dare World Radio **ne prikuplja automatski** nikakve lične podatke (kao što su vaše ime, broj telefona, kontakti, tačna ili približna GPS lokacija, kamera, mikrofon, SMS poruke, lista poziva ili reklamni identifikatori uređaja).

### 2.2 Podaci koji se čuvaju lokalno na vašem uređaju
Radi osnovnog funkcionisanja, aplikacija čuva sledeće podatke **isključivo lokalno na vašem uređaju** (u privatnom skladištu aplikacije i, kada izaberete da snimke sačuvate eksterno, u folderu koji sami odaberete putem Android Storage Access Framework-a):
- **Podešavanja aplikacije (`DataStore` / `SharedPreferences`):** Izabrani jezik interfejsa, tema i režim visokog kontrasta, veličina teksta, TalkBack podešavanja pristupačnosti, uključivanje/isključivanje vizuelnih animacija, podešavanja 10-pojasnog ekvilajzera i prilagođeni EQ profili, ponašanje reprodukcije (automatsko ponovno povezivanje, nastavak posle telefonskog poziva, pokretanje poslednje stanice, ponašanje pri prekidu Bluetooth veze), podešavanja snimanja (format, kvalitet, folder), zakazani alarmi/snimanja i vreme poslednje sinhronizacije kataloga i provere ažuriranja.
- **Korisnička baza podataka (`user_data.db`):** Vaše omiljene radio-stanice, kategorije omiljenih stanica, lokalna 30-dnevna arhiva obrisanih favorita (radi lakog vraćanja), prilagođene radio-stanice koje ste sami dodali i istorija slušanja (do 50 poslednjih stanica). Istoriju slušanja možete isključiti ili obrisati u bilo kom trenutku u sekciji **Podešavanja**.
- **Katalog stanica (`catalog.db`):** Lokalna offline baza javnih internet radio-stanica i njihovih metapodataka.
- **Audio-snimci:** Radio-strimovi uživo koje sami odlučite da snimite čuvaju se lokalno na vašem uređaju. Vi u potpunosti kontrolišete preimenovanje, izvoz, deljenje (putem Android Sharesheet-a), postavljanje kao melodiju zvona i brisanje snimaka.
- **Keš javne statistike preuzimanja (`download_stats_cache.json`):** Privremeni lokalni keš (6 sati) javnog broja preuzimanja sa GitHub-a kada otvorite ekran **Statistika preuzimanja**.

### 2.3 Dobrovoljni predlozi i komunikacija korisnika
Korisnik može dobrovoljno da kontaktira autora ili pošalje predlog za katalog:
- **Predlaganje nove stanice ili prijava problema sa stanicom:** Ako koristite dijaloge *Dodaj radio-stanicu* ili *Prijavi problem sa stanicom*, pripremaju se isključivo podaci o stanici koje ste uneli (naziv stanice, država, grad, URL strima, žanr, opis i platforma `"Android"`) za slanje putem unapred popunjene GitHub Issue forme u pregledaču, unapred popunjene e-pošte na adresu `dare.tadija@gmail.com` ili konfigurisanog servera za prosleđivanje. Aplikacija ne dodaje lične identifikatore uređaja.
- **Direktan kontakt e-poštom:** Ako pošaljete poruku na `dare.tadija@gmail.com`, vaša e-mail adresa i sadržaj poruke koriste se isključivo za odgovor na vaš upit ili tehničku podršku.
- **Opciona sinhronizacija favorita u oblaku:** Aplikacija sadrži klijentsku podršku za opcionu sinhronizaciju favorita između uređaja (`FavoritesCloudSyncClient`). Ukoliko ikada ručno konfigurišete server za sinhronizaciju i prijavite se e-poštom i lozinkom, podaci za prijavu šalju se putem HTTPS-a radi dobijanja tokena sesije. Lozinka se **nikada** ne čuva lokalno na uređaju; u privatnom skladištu aplikacije čuvaju se samo adresa servera, e-mail adresa, token sesije i vreme poslednje sinhronizacije dok se ne odjavite.

### 2.4 Android sistemska rezervna kopija
Aplikacija podržava standardni Android Auto Backup (`android:allowBackup="true"`). Ako na svom Android uređaju imate uključenu sistemsku rezervnu kopiju, Android može sačuvati lokalna podešavanja i bazu korisnika na vaš lični Google Drive u skladu sa politikom Android sistema. Ovu opciju možete isključiti u podešavanjima uređaja.

---

## 3. Servisi trećih strana i mrežne veze

Zbog prirode internet radija i opcionih provera kataloga i ažuriranja, aplikacija ostvaruje veze sa sledećim spoljnim servisima:

### 3.1 Serveri trećih strana za radio-strimove i logotipe stanica
Kada slušate, testirate ili snimate radio-stanicu, ili kada se učitava logotip (favicon) stanice, aplikacija se povezuje direktno na server treće strane — radio-emitera (putem HTTPS-a ili HTTP-a, jer veliki broj javnih Icecast/Shoutcast radio-strimova širom sveta i dalje koristi HTTP). Ako kliknete na web-sajt stanice, link se otvara u vašem podrazumevanom internet pregledaču.
- Kao kod svake standardne internet veze, server radio-emitera prima vašu IP adresu i standardna HTTP zaglavlja (npr. `User-Agent: DareWorldRadioAndroid/<verzija>` i `Icy-MetaData: 1`).
- Autor aplikacije Dare World Radio nema kontrolu nad serverima trećih strana niti nad njihovim politikama privatnosti.

### 3.2 GitHub (`github.com`, `api.github.com`, `raw.githubusercontent.com`)
Aplikacija se povezuje sa GitHub-om putem HTTPS-a u sledeće svrhe:
- **Ažuriranje kataloga:** Preuzimanje proverenih ažuriranja kataloga radio-stanica (`curated_stations.json`, `catalog-manifest.json`, `catalog.db.gz`).
- **Provera ažuriranja aplikacije:** Provera da li postoji novija stabilna verzija aplikacije (`update-manifest.json` i GitHub Releases). Kada je aplikacija instalirana putem **Google Play** prodavnice, ažuriranja se preusmeravaju na Google Play. Kada je instalirana van Google Play-a (npr. GitHub ili Uptodown), korisnik može opciono preuzeti potpisani APK proveren SHA-256 kontrolnim zbirom.
- **Javna statistika preuzimanja:** Učitavanje javnog broja preuzimanja sa zvaničnih Dare World Radio GitHub repozitorijuma kada korisnik otvori sekciju *Statistika preuzimanja*.
- **Opcioni predlozi stanica i prijave problema:** Otvaranje unapred popunjene GitHub forme ili pregled javnih statusa prijava.

Obrada standardnih mrežnih podataka od strane GitHub-a regulisana je [GitHub Politikom privatnosti](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement).

### 3.3 Radio Browser API (`*.api.radio-browser.info`)
Aplikacija može slati HTTPS upite javnim serverima zajednice [Radio Browser API](https://www.radio-browser.info/) (`de1`, `fi1`, `at1`, `nl1`) radi učitavanja javnih lista radio-stanica. Ne šalju se nikakvi lični podaci — samo standardna HTTP zaglavlja (`User-Agent` i IP adresa).

### 3.4 Google provera povezanosti (`connectivitycheck.gstatic.com/generate_204`)
Prilikom provere ažuriranja, ako Android prijavi aktivnu mrežu čiji status pristupa internetu nije potvrđen, aplikacija može izvršiti kratak `HEAD` zahtev ka `https://connectivitycheck.gstatic.com/generate_204` isključivo radi razlikovanja odsustva interneta od nedostupnosti servera. Ne prenose se nikakvi lični podaci.

### 3.5 Zvanični linkovi zajednice (Telegram i WhatsApp)
Sekcija **Naša zajednica** sadrži opcione linkove do zvanične Telegram grupe, WhatsApp grupe i Telegram profila autora. Aplikacija deklariše vidljivost paketa (`<queries>`) za Telegram i WhatsApp isključivo kako bi se ovi linkovi otvorili u odgovarajućoj aplikaciji ako je instalirana (ili u pregledaču ako nije). Pridruživanje grupama je potpuno dobrovoljno i podleže politikama privatnosti servisa Telegram i WhatsApp.

---

## 4. Android dozvole koje aplikacija koristi

Dare World Radio traži isključivo dozvole neophodne za svoje funkcije:

| Dozvola | Svrha |
| :--- | :--- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Reprodukcija internet radija, učitavanje logotipa stanica, provera mreže i opciono ažuriranje kataloga ili aplikacije. |
| `WAKE_LOCK`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Pouzdan rad reprodukcije, snimanja uživo i radio-alarma u pozadini i pri zaključanom ekranu. |
| `POST_NOTIFICATIONS` | Prikaz kontrola plejera, statusa snimanja, alarma i obaveštenja o ažuriranju na Androidu 13+. |
| `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM` | Vraćanje i tačno pokretanje zakazanih radio-alarma i zakazanih snimanja nakon ponovnog pokretanja uređaja. |
| `REQUEST_INSTALL_PACKAGES` | Koristi se isključivo za instalaciju ažuriranja preuzetih van Google Play prodavnice (ne koristi se za Google Play instalacije). |
| `WRITE_SETTINGS` | Traži se samo ako korisnik izričito izabere opciju da sačuvani snimak postavi kao melodiju zvona. |

---

## 5. Čuvanje podataka i bezbednost

- **Period čuvanja:** Sva lokalna podešavanja, favoriti, prilagođene stanice, istorija slušanja i snimci ostaju na vašem uređaju dok ih ne izmenite, obrišete ili deinstalirate aplikaciju. Obrisani favoriti čuvaju se lokalno u istoriji brisanja do 30 dana radi oporavka, nakon čega se automatski brišu.
- **Mere bezbednosti:**
  - Sve veze ka GitHub-u, Radio Browser API-ju i manifestima ažuriranja koriste **HTTPS (TLS)** enkripciju.
  - Ažuriranja kataloga i APK paketi kriptografski se proveravaju pomoću **SHA-256** kontrolnog zbira pre instalacije.
  - Aplikacija ne sadrži ugrađene tajne ključeve, lozinke niti alate za praćenje.
  - Napomena: Pošto veliki broj javnih internet radio-stanica i dalje emituje putem nešifrovanog HTTP protokola, pojedini audio-strimovi koriste HTTP ili HTTPS u zavisnosti od samog emitera.

---

## 6. Prava i kontrola korisnika

U skladu sa važećim propisima o zaštiti podataka (uključujući **GDPR**), imate potpunu kontrolu nad svojim podacima:
- **Isključivanje i brisanje istorije:** Istoriju slušanja možete isključiti ili obrisati u bilo kom trenutku u **Podešavanjima**.
- **Izvoz, izmena i brisanje lokalnih podataka:** Možete uređivati, izvoziti ili brisati favorite, prilagođene stanice, EQ profile i snimke direktno u aplikaciji, ili obrisati sve podatke aplikacije kroz podešavanja Androida / deinstalacijom aplikacije.
- **Isključivanje automatskih provera:** Automatsko ažuriranje kataloga i proveru ažuriranja aplikacije možete isključiti u **Podešavanjima**.
- **Pristup i brisanje dobrovoljne komunikacije:** Ako ste poslali e-poštu autoru ili javni predlog/prijavu stanice, možete pisati na [dare.tadija@gmail.com](mailto:dare.tadija@gmail.com) radi pristupa, ispravke ili uklanjanja vaše poruke/prijave.

---

## 7. Privatnost dece

Dare World Radio svesno ne prikuplja lične podatke dece mlađe od 13 godina (ili zakonske granice u vašoj zemlji). Pošto aplikacija ne prikuplja lične podatke i ne zahteva registraciju, autor ne prikuplja podatke o deci. Ako smatrate da je dete dobrovoljno poslalo lične podatke putem e-pošte, kontaktirajte nas na [dare.tadija@gmail.com](mailto:dare.tadija@gmail.com) kako bismo ih odmah obrisali.

---

## 8. Izmene ove Politike privatnosti

Ova Politika privatnosti može biti povremeno ažurirana radi usklađivanja sa novim funkcionalnostima aplikacije ili zakonskim zahtevima. Svaka izmena biće objavljena na ovoj stranici sa ažuriranim datumom u polju **„Poslednje ažuriranje“**.

---

## 9. Kontakt autora

Za sva pitanja, zahteve ili sugestije u vezi sa ovom Politikom privatnosti ili aplikacijom Dare World Radio, kontaktirajte autora:

- **Autor:** Darko Tadić
- **E-pošta:** [dare.tadija@gmail.com](mailto:dare.tadija@gmail.com)
- **GitHub repozitorijum:** [https://github.com/daretadija-code/dare-world-radio-android](https://github.com/daretadija-code/dare-world-radio-android)
