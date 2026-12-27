# Magma Player V2

Player musicale Android per file locali, realizzato con Kotlin, Jetpack Compose, Media3 e Room. Include il motore atmosferico con dati Open-Meteo facoltativi, due modalità di controllo del player, un widget e un filtro per la libreria.

## Compilazione

Servono JDK 17 o compatibile e Android SDK 35. Apri il progetto in Android Studio oppure esegui il wrapper Gradle.

    ./gradlew assembleDebug testReleaseUnitTest

Su Windows usa gradlew.bat. Android Studio crea local.properties per la posizione dell'SDK.

La firma di distribuzione usa signing.properties nella radice del progetto, con i campi storeFile, storePassword, keyAlias e keyPassword. In assenza di questo file, la variante release usa la firma di debug per le build di prova.

## Attribuzioni

Le curve di equalizzazione di VLC provengono dal [sorgente VideoLAN 3.0.24](https://github.com/videolan/vlc/blob/3.0.24/modules/audio_filter/equalizer_presets.h). Il testo della licenza è incluso in [app/src/main/assets/licenses/VLC-LGPL-2.1.txt](app/src/main/assets/licenses/VLC-LGPL-2.1.txt).
