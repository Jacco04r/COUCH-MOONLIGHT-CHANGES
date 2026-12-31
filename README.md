# Couch Moonlight

**Moonlight dal divano: i giochi del tuo PC sulla TV, con il controller collegato alla TV via Bluetooth.**

L'app si chiama **Moonlight F12**: è una versione modificata di [Moonlight per Android](https://github.com/moonlight-stream/moonlight-android), pensata per Android TV. Il gioco gira sul PC, l'immagine arriva alla TV tramite la rete di casa e i comandi del controller tornano al PC.

> **Fatto principalmente da un'IA.** Codice, strumenti e guida sono stati scritti in gran parte da **Claude Opus**, l'IA di Anthropic. L'idea, le scelte e le prove su PC e TV veri sono di chi ha creato questa repository. Vedi [Chi l'ha fatto](#chi-lha-fatto).

![Schermata iniziale](docs/immagini/home.png)
*Schermata iniziale. Il nome del PC è stato sostituito.*

## Cosa ha in più

| Comando, mentre giochi | Cosa fa |
|---|---|
| **Home/Xbox** (premi e rilascia) | Screenshot di Steam (F12) |
| **Home + Y** | Torna alla schermata iniziale della TV |
| **Home + X** | Apre il menu di Steam (Shift+Tab) |

Normalmente Android TV si prende il tasto Home e ti butta fuori dal gioco: qui non succede. Fuori dallo streaming il tasto funziona come sempre, e il telecomando non viene mai toccato.

Inoltre:
- grafica più chiara, leggibile dal divano
- preset pronto: **1080p, 60 FPS, 15 Mbps**, adatto alle TV con solo Wi-Fi a 2,4 GHz
- voce per disattivare la vibrazione, che via Bluetooth può disturbare il Wi-Fi a 2,4 GHz
- meno lavoro per la TV durante lo streaming
- si installa **accanto** al Moonlight originale, senza sostituirlo

![Impostazioni](docs/immagini/impostazioni.png)

## Guida passo passo

### Cosa serve
- un PC Windows con i giochi e Steam
- una TV (o un box) con **Android TV 5.0 o successivo**
- un controller Bluetooth, per esempio quello Xbox
- PC e TV sulla **stessa rete di casa**

### 1. Prepara il PC
1. Installa [Sunshine](https://github.com/LizardByte/Sunshine/releases), il programma che trasmette il gioco.
2. Apri `https://localhost:47990` nel browser. L'avviso sul certificato è normale: è una pagina del tuo PC.
3. Crea nome utente e password.

### 2. Collega il controller alla TV
1. Sulla TV apri **Impostazioni → Telecomandi e accessori → Aggiungi accessorio**.
2. Metti il controller in abbinamento. Su quello Xbox tieni premuto il tastino in alto finché il logo lampeggia veloce.
3. Selezionalo sulla TV.

### 3. Installa l'app sulla TV
Scarica l'APK dalla pagina [Releases](https://github.com/Jacco04r/COUCH-MOONLIGHT-CHANGES/releases), se presente, oppure [compilalo](#compilare-lapp).

**Dal PC, via rete (ADB):**
1. Sulla TV: **Impostazioni → Preferenze dispositivo → Informazioni**, premi 7 volte su **Build**.
2. In **Opzioni sviluppatore** attiva **Debug USB** (o **Debug di rete**).
3. Trova l'indirizzo IP della TV in **Impostazioni → Rete**.
4. Sul PC scarica [Android platform-tools](https://developer.android.com/tools/releases/platform-tools), apri un terminale in quella cartella e scrivi, con il tuo indirizzo:
   ```
   adb connect 192.168.1.100:5555
   adb install -r MoonlightF12.apk
   ```
5. Sulla TV accetta la richiesta di debug.

**Senza PC:** copia l'APK su una chiavetta e aprilo sulla TV con un gestore di file.

### 4. Attiva il tasto Home
1. Sulla TV: **Impostazioni → Preferenze dispositivo → Accessibilità**.
2. Attiva **Moonlight F12: tasto Home → screenshot Steam**.

Nelle impostazioni dell'app, **Servizio tasto Home** deve risultare **Attivo**. Il servizio ascolta i tasti solo durante lo streaming, non legge lo schermo e non raccoglie dati.

### 5. Abbina TV e PC
1. Apri **Moonlight F12**: il PC dovrebbe comparire da solo. Altrimenti usa **+** e scrivi il suo indirizzo IP.
2. Selezionalo: sulla TV appare un **PIN**.
3. Sul PC, nella pagina di Sunshine, apri **PIN** e scrivilo.

### 6. Gioca
1. Apri il PC in Moonlight F12 e scegli **Steam Big Picture**.
2. Avvia un gioco con il controller.
3. Prova **Home**: Steam deve salvare uno screenshot.

## Se scatta
1. **Cavo di rete** tra TV e router: è la soluzione migliore.
2. **Wi-Fi 5 GHz**, se la TV lo supporta.
3. Tieni **15 Mbps e 60 FPS**, e limita a 60 FPS anche il gioco.
4. Tieni la scheda video del PC **sotto il 90%**.
5. Solo Wi-Fi a 2,4 GHz? Imposta sul router la larghezza di canale a **20 MHz**.

Sulla TV usata per le prove restava uno scatto di pochi secondi ogni 5 minuti circa. Con ogni probabilità viene dal chip Wi-Fi, e l'app non può evitarlo.

## Strumenti facoltativi per il PC
Sono nella cartella [`strumenti-pc`](strumenti-pc). Non servono per giocare.

| File | Cosa fa |
|---|---|
| `tv-wifi-stabile.ps1` | Ferma la ricerca automatica delle reti sulla TV, che causa piccoli scatti. Porta un gioco davanti a Steam e cambia gli Hz del monitor mentre è aperto |
| `schermo-hz.ps1` | Mostra o cambia gli Hz del monitor |
| `wifiscan.jar`, `WifiScan.java` | Il comando usato sulla TV, con il suo codice |

**Per usarli:**
1. Metti la cartella `platform-tools` dentro `strumenti-pc`.
2. Apri `tv-wifi-stabile.ps1` con Blocco note e cambia le righe sotto **DA MODIFICARE**.
3. Avvialo da PowerShell, dentro la cartella:
   ```
   powershell -ExecutionPolicy RemoteSigned -File .\tv-wifi-stabile.ps1
   ```
4. Per farlo partire con Windows, metti un collegamento a quel comando nella cartella che si apre con `Win+R` → `shell:startup`.

**Da sapere:**
- Richiede il debug di rete sempre attivo sulla TV: usalo solo su una rete di casa di cui ti fidi. Se non lo usi, spegni il debug dopo l'installazione.
- Se il Wi-Fi della TV cade, dopo circa 20 secondi la ricerca si riaccende per potersi ricollegare. La caduta vera non è stata provata.
- Per annullare tutto: chiudi lo script e riavvia la TV.
- Provato solo su una TV con Android 9. La versione qui è quella usata nelle prove, con le impostazioni spostate in cima al file.

## Compilare l'app
Servono JDK 21, Android SDK e NDK `30.0.16248370`.

```
git clone --recursive https://github.com/Jacco04r/COUCH-MOONLIGHT-CHANGES.git
cd COUCH-MOONLIGHT-CHANGES
./gradlew assembleNonRootRelease
```

L'APK è in `app/build/outputs/apk/nonRoot/release/`. Senza un file `keystore.properties` viene firmato con la chiave di debug del tuo computer: funziona, ma non può aggiornare una copia firmata da altri. In quel caso disinstalla prima quella vecchia.

## Chi l'ha fatto
- **Claude Opus (Anthropic)**, IA: ha scritto la maggior parte di codice, strumenti e guida
- **Il proprietario di questa repository**: idea, scelte e prove su PC e TV veri
- **Il team di [Moonlight](https://github.com/moonlight-stream/moonlight-android)**: l'app originale, su cui si basa tutto. Il loro testo è in [README-moonlight.md](README-moonlight.md)
- **[Sunshine](https://github.com/LizardByte/Sunshine)**: il programma che trasmette dal PC

Progetto personale e non ufficiale, non collegato a Moonlight, Valve, Microsoft o Anthropic. Per i problemi di questa versione non scrivere al team di Moonlight.

## Licenza
[GNU GPL v3](LICENSE.txt), come Moonlight.
