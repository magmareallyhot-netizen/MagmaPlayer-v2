<p align="center">
  <img src="assets/logo.svg" width="128" alt="Logo di Magma Player">
</p>

<h1 align="center">Magma Player V2</h1>

<p align="center">
  La tua musica su Android, con un vinile che gira e un paesaggio che segue il meteo.<br>
  Suona i file che hai già sul telefono. Senza account, senza pubblicità e senza statistiche.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/versione-2.0.0-F84E1A" alt="Versione 2.0.0">
  <img src="https://img.shields.io/badge/Android-10%20o%20successivo-444444" alt="Android 10 o successivo">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF" alt="Scritto in Kotlin con Jetpack Compose">
</p>

<p align="center">
  <img src="assets/player.png" width="300" alt="Il player: vinile che gira, forma d'onda e comandi, con il monte sullo sfondo">
  &nbsp;&nbsp;
  <img src="assets/testo.png" width="300" alt="La vista del testo: disco in alto e riga cantata in evidenza">
</p>

## Funzioni

- **La tua libreria:** brani, album e artisti, con ricerca, ordinamento e cartelle a scelta. Il filtro **Solo musica** nasconde vocali, suonerie e registrazioni.
- **Due modi di usare il player:** pulsanti classici, oppure un vinile più grande da toccare e scorrere.
- **Testo delle canzoni:** la riga cantata si illumina a tempo, come al karaoke.
- **Forma d'onda** del brano: toccala o trascinala per spostarti.
- **Playlist e coda**, da riordinare trascinando.
- **Equalizzatore** con 18 preset di VLC, quelli del dispositivo e Bass Boost. È spento finché non lo attivi.
- **Informazioni audio:** formato, codec, campionamento, bit depth e bitrate del file.
- **Fuori dall'app:** musica in background, comandi nella notifica e widget per la schermata Home.
- **Due stili:** Liquid Glass, con vetro da regolare a piacere, e Modernism, con superfici piene.
- **Lingue:** italiano, inglese e spagnolo.

## Atmosfera

Lo sfondo è una scena animata: cielo, monte, alberi, luna, pioggia, neve, nebbia e fulmini. Può seguire il meteo vero della tua città oppure restare sulla scena che scegli tu.

<p align="center">
  <img src="assets/meteo.png" width="820" alt="Sei scene: alba, tramonto, notte, pioggia, temporale e neve">
</p>

Da **Impostazioni → Aspetto → Atmosfera** regoli effetti, intensità, velocità e parallasse. Se il telefono fatica, lì trovi anche **Prestazioni ridotte** e **Riduci animazioni**.

## Testo delle canzoni

Nel player tocca l'icona del testo in alto. Magma Player lo cerca in quest'ordine:

1. il file che hai aggiunto tu con **Aggiungi testo**: `.lrc` a tempo oppure `.txt`;
2. un file `.lrc` accanto al brano e con lo stesso nome;
3. il testo salvato dentro il brano.

I testi non vengono cercati né scaricati da Internet.

## Installazione

Scarica l'APK dall'[ultima release](https://github.com/magmareallyhot-netizen/MagmaPlayer-v2/releases/latest) e aprilo sul telefono. Serve Android 10 o successivo.

### Compilare dal codice

Servono **JDK 17** e **Android SDK 35**.

1. Scarica il progetto e aprilo in Android Studio, che imposta da solo la posizione dell'SDK.
2. Collega un telefono con **Debug USB** attivo e premi **Run**.

Oppure, da terminale:

```
./gradlew assembleRelease testReleaseUnitTest
```

Su Windows usa `gradlew.bat`. L'APK è in `app/build/outputs/apk/release/`.

### Firma

Per distribuire l'app crea `signing.properties` nella cartella principale, con `storeFile`, `storePassword`, `keyAlias` e `keyPassword`. Git lo ignora, insieme ai file delle chiavi: non pubblicarli. Senza quel file l'APK usa la firma di debug, adatta solo alle prove.

## Com'è fatto

Kotlin, Jetpack Compose, Media3 (ExoPlayer), Room e Hilt. Cielo e vetro sono disegnati dalla GPU con shader AGSL; dove non sono disponibili c'è una versione più semplice.

| Cartella | Contenuto |
|---|---|
| `audio` | Forma d'onda, ritmo, formati e testi |
| `player` | Riproduzione, equalizzatore e notifica |
| `data` | Libreria, playlist e scansione dei file |
| `weather` | Meteo e impostazioni dell'atmosfera |
| `ui` | Schermate, componenti, scena animata e temi |
| `widget` | Widget per la schermata Home |

Le cartelle sono in `app/src/main/java/com/magma/player`.

## Limiti

- Suona solo file presenti sul telefono: niente streaming.
- Da Android 13 il sistema può nascondere i file `.lrc` accanto ai brani. Aggiungi la cartella da **Cartelle**, oppure usa **Aggiungi testo**.
- Vetro e scene animate impegnano la scheda grafica: sui telefoni economici il player non arriva a 60 immagini al secondo.
- Questa versione è stata provata su un solo telefono vero, un Realme RMX3890 con Android 15.

## Novità

Cosa cambia in ogni versione: [CHANGELOG.md](CHANGELOG.md).

## Privacy

Musica, playlist e testi restano sul telefono. L'app si collega a Internet solo per il meteo, se lo attivi: [Open-Meteo](https://open-meteo.com) riceve il nome della città che cerchi oppure la posizione approssimativa, arrotondata a circa un chilometro.

## Attribuzioni

- Dati meteo di [Open-Meteo](https://open-meteo.com); ricerca delle città con dati [GeoNames](https://www.geonames.org).
- Curve dell'equalizzatore da [VLC 3.0.24](https://github.com/videolan/vlc/blob/3.0.24/modules/audio_filter/equalizer_presets.h) di VideoLAN, con licenza [LGPL 2.1](app/src/main/assets/licenses/VLC-LGPL-2.1.txt).
