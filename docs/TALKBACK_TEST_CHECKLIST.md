# Lista praktičnih testova na Android telefonu (sa TalkBack čitačem ekrana)

Ova lista služi za praktičnu proveru aplikacije **Dare World Radio 2.6.1 (Android)** na stvarnom Android telefonu (Android 8.0–15).

## 1. Instalacija i prvo pokretanje
- [ ] Instalirati potpisani `Dare-World-Radio-2.6.1-Android.apk` na telefon.
- [ ] Proveriti da li se prikazuje plava ikona globusa sa radio-talasima (isti identitet kao Windows verzija) i početni ekran (*Splash Screen*).
- [ ] Sačekati prvo raspakivanje kataloga (1–3 sekunde) i proveriti da li kartica **Katalog** prikazuje ~65.377 stanica, 234 države i 3.877 gradova.

## 2. TalkBack pristupačnost i navigacija bez gledanja u ekran
- [ ] Uključiti **TalkBack** na telefonu.
- [ ] Prevlačenjem sleva nadesno proveriti logičan redosled fokusa: Gornja traka → Naslov → Filteri → Lista stanica → Mini-plejer → Donja navigacija.
- [ ] Proveriti navigaciju po naslovima (*Headings*) u TalkBack-u — da li prepoznaje sve naslove ekrana i sekcija.
- [ ] Proveriti čitanje kartice stanice: da li se naziv, grad, država, žanr i status reprodukcije čitaju **samo jednom** (bez dupliranja).
- [ ] Otvoriti **TalkBack radnje (Actions)** na kartici stanice i proveriti opcije: *Pusti/Zaustavi*, *Dodaj/Ukloni iz omiljenih*, *Kopiraj URL strima*.
- [ ] Proveriti da su sva dugmad lako dostupna prstom (min. 48 dp) i da nijedno dugme nema praznu najavu („Neoznačeno dugme“).

## 3. Pregledanje kataloga i pretraga
- [ ] Izabrati filter **Ex-YU** i proveriti Srbiju, BiH, Hrvatsku, Crnu Goru, Sloveniju i Severnu Makedoniju.
- [ ] Proveriti lanac: **Kontinent → Država → Grad** (npr. Evropa → Srbija → Beograd / Novi Sad / Niš).
- [ ] Proveriti filtere **Kategorije** i **Žanrovi**, kao i **Poništi filtere**.
- [ ] Na kartici **Pretraga** uneti `Београд`, zatim `Beograd`, zatim `Čačak` i proveriti brzinu, tačnost i TalkBack najavu broja rezultata.
- [ ] Isprobati svih 5 opsega pretrage: *Sva polja*, *Naziv*, *Država*, *Grad*, *Žanr*.

## 4. Reprodukcija, pozadinski rad i zaključani ekran
- [ ] Pustiti stanicu (npr. Radio Beograd 1, Naxi Radio, BBC World Service) i proveriti najavu *Povezivanje...* → *Reprodukuje se...*.
- [ ] Zaključati ekran i proveriti da li radio nastavlja da svira u pozadini.
- [ ] Na zaključanom ekranu i u traci obaveštenja proveriti dugmad **Pusti/Pauza**, **Sledeća** i **Prethodna stanica**.
- [ ] Proveriti prikaz živih **ICY *Now Playing*** informacija (naziv pesme/izvođača) u mini-plejeru i u dijalogu **Trenutno se emituje**.
- [ ] Proveriti reakciju na dolazni telefonski poziv, isključenje slušalica i kratak prekid Wi-Fi veze (automatsko ponovno povezivanje).
- [ ] Proveriti kontrole preko Bluetooth slušalica i Bluetooth tastature (`Enter`, `Ctrl+P`, `Ctrl+S`, `Ctrl+F`, `Ctrl+1..5`).
- [ ] Podesiti **Tajmer za spavanje** (npr. 15 min) i proveriti odbrojavanje i zaustavljanje.

## 5. Omiljene, kategorije, Moje stanice, istorija i podešavanja
- [ ] Dodati nekoliko stanica u **Omiljene**, napraviti **Novu kategoriju** i premestiti stanicu u tu kategoriju.
- [ ] Ručno dodati sopstvenu stanicu (**Dodaj svoju stanicu**), pustiti je i zatim obrisati.
- [ ] Proveriti karticu **Nedavno** i brisanje istorije uz dijalog potvrde.
- [ ] U **Podešavanjima** promeniti jezik: **Srpski (latinica)** → **Српски (ћирилица)** → **English** i proveriti trenutnu promenu teksta bez restarta.
- [ ] Isprobati teme (**Svetla**, **Tamna**, **Visoki kontrast**) i uvećanje teksta do **150%**.
- [ ] Isprobati **Izvezi omiljene (JSON)** i **Uvezi omiljene (JSON)** i proveriti da li se čuva `station_uuid`.
- [ ] Isprobati **Proveri ažuriranje kataloga (SHA-256)** i proveriti da omiljene stanice i podešavanja ostaju netaknuti.

## 3.8.5 – Jezik aplikacije i međunarodna lokalizacija (TalkBack)
- [ ] **Čista instalacija, telefon na engleskom (en-US):** ceo interfejs je na engleskom (Catalog, Search, Favorites, Recent, Settings), bez ijedne srpske reči.
- [ ] **Čista instalacija, telefon na nemačkom / francuskom / španskom / italijanskom / portugalskom / ruskom / poljskom / turskom / hrvatskom / bosanskom / makedonskom / slovenačkom:** interfejs je na tom jeziku.
- [ ] **Čista instalacija, telefon na srpskom (latinica sr-Latn ili ćirilica sr):** interfejs je na srpskom u odgovarajućem pismu.
- [ ] **Čista instalacija, nepodržan jezik (npr. japanski, arapski, holandski):** interfejs je na **engleskom**.
- [ ] **Podešavanja → Jezik aplikacije:** TalkBack čita „Automatski (jezik telefona), izabrano, radio-dugme“ i opis sa trenutno korišćenim jezikom; svih 15 jezika je u jednoj grupi radio-dugmadi, a nazivi jezika se izgovaraju odgovarajućim glasom.
- [ ] **Ručni izbor (npr. Deutsch):** interfejs se odmah menja, TalkBack najavljuje promenu na novom jeziku; izbor ostaje posle zatvaranja aplikacije, restarta telefona i ažuriranja aplikacije.
- [ ] **Povratak na „Automatski“:** aplikacija ponovo prati jezik telefona.
- [ ] **Promena jezika telefona dok je aktivan „Automatski“:** po povratku u aplikaciju interfejs je na novom jeziku, bez ponovne instalacije.
- [ ] **Android 13+:** Podešavanja telefona → Aplikacije → Dare World Radio → Jezik: izbor jezika radi dok je u aplikaciji aktivan „Automatski“.
- [ ] Obaveštenja snimanja, alarma i dostupnog ažuriranja su na jeziku aplikacije.
- [ ] Nazivi radio-stanica, URL adrese i nazivi emisija ostaju u originalu.
