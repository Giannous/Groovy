# Groove Editor – contesto del progetto

Web app **solo front-end** per creare spartiti di batteria e mandarli agli studenti tramite link.
Nasce per sostituire i link di Groove Scribe (mikeslessons.com/groove) che l'insegnante di batteria
(Amedeo) manda agli studenti. L'utente finale usa soprattutto **Android + Chrome**.
Interfaccia e testi **in italiano**.

## Struttura

```
src/index.src.html     ← SORGENTE: si modifica solo questo (HTML + CSS + JS in un file)
vendor/abcjs-basic-min.js  ← abcjs 6.7.2 (per lo spartito, ora non usato), licenza MIT in vendor/
build.py               ← crea index.html (inlinea abcjs solo se c'è <!--ABCJS-->)
index.html             ← GENERATO, è il file pubblicato su GitHub Pages. Non modificarlo a mano.
tests/test_editor.py   ← test end-to-end Playwright (Chromium)
```

Flusso di lavoro: modifica `src/index.src.html` → `python3 build.py` → `python3 tests/test_editor.py` (deve stampare `TUTTO OK`).
Prerequisiti test: `pip install playwright && python3 -m playwright install chromium`.

**Vincolo fondamentale: `index.html` deve restare un unico file autonomo** (niente file esterni, niente CDN,
niente build step JS / framework). Serve perché: (1) funziona offline aperto come file sul telefono;
(2) l'app salva nuovi file HTML copiando sé stessa (vedi sotto).

## Due modalità, un solo file

- **Modifica** (`DATA.mode = 'edit'`): pannello editor, celle cliccabili, gestione parti/battute, import, salvataggio, link.
- **Ascolto/studente** (`'player'`): solo griglia e play. In fondo c'è sempre il tasto "✏️ Modifica".

All'avvio:
1. legge i dati da `<script id="groove-data" type="application/json">` nell'`<head>`;
2. se l'URL ha `#g=...` (link studente), li sostituisce con quelli del link e va in modalità ascolto.

## Modello dati

```js
DATA = { title, tempo, mode: 'edit'|'player',
  sections: [ { name, measures: [ { res, C, R, H, T1, S, T4, K } ] } ] }
```
- Solo **4/4**. Ogni battuta ha **48 posizioni** (12 per quarto) per ogni strumento: stringa di 48 caratteri, `-` = vuoto.
- `res` = griglia mostrata/modificabile: 8 (ottavi), 16 (sedicesimi), 12 (terzine di 8vi), 24 (terzine di 16mi), 48 (fine, solo da import).
  Posizione di una cella = `c * (48/res)`. Cambiando `res` i colpi fuori griglia vengono cancellati (con conferma).
- Strumenti (`INST = ['C','R','H','T1','S','T4','K']`) e valori (`CYC`, il tap cicla i valori):
  | chiave | riga | valori |
  |---|---|---|
  | C | Crash | `c` |
  | R | Ride | `r` |
  | H | Hi-hat | `x` chiuso, `o` aperto |
  | T1 | Tom 1 | `o` |
  | S | Rullante | `o` normale, `O` accento, `g` ghost, `x` cross-stick |
  | T4 | Tom basso (timpano) | `o` |
  | K | Cassa | `o` |
- **Storico**: fino alla v1 c'era una riga unica "Piatti" (`H` con `x/o/c/r`). `fix(m)` migra automaticamente `c`→`C` e `r`→`R`.
  Mantenere questa migrazione: esistono link e file salvati in quel formato.

## Link per studenti (`#g=`)

`makeLink()` / `readLink()`. Formato: `<url pagina>#g=<prefisso><base64url>`
- prefisso `z` = JSON compresso con `CompressionStream('deflate-raw')`; `j` = JSON non compresso (fallback).
- **v2** (attuale): `{v:2, t:titolo, b:bpm, s:[[nomeParte, [[res, "H:....", "S:....", ...], ...]], ...]}` — salva solo le righe non vuote.
- **v1** (vecchio): `{v:1, ..., s:[[nome, [[res, H, T1, S, T4, K]]]]}` posizionale. `unpackData` gestisce entrambi. **Non rompere la compatibilità**: i link già inviati devono continuare a funzionare. Se cambi formato, crea v3 e continua a leggere v1/v2.
- Il frammento `#` non arriva al server: nessun dato salvato online. Lunghezze tipiche: 8 battute ≈ 280 caratteri, 64 battute ripetitive ≈ 750.
- Pulsante principale "📤 Condividi": crea il link e apre `navigator.share({url})`; senza share copia il link negli appunti.
- Se aperta da `file://` Condividi avvisa che serve la versione online.

## Salvataggio come file

`SRC` = copia di `document.documentElement.outerHTML` presa **all'avvio, prima di qualsiasi modifica al DOM**
(lo script è in fondo al body). `buildFile(mode)` sostituisce il contenuto di `#groove-data` e il `<title>` e scarica il file
(`<a download>` con Blob). Unico pulsante: "💾 Salva file di backup" → `<titolo>_backup.html`, si riapre in modifica.
Conseguenza: qualsiasi codice che modifichi il DOM prima della riga `const SRC = ...` romperebbe i file salvati.

## Import da Groove Scribe

`parseGrooveURL()`: incollando testo (anche un messaggio intero) prende tutti gli URL, ognuno diventa una parte "Parte N".
Supporta `TimeSig=4/4`, `Div` divisore di 48 (8, 12, 16, 24, 48), parametri `H S K/B T1–T4 Measures Tempo` (case-insensitive).
Mappatura: H `c`→Crash, `r/b`→Ride, `x/X/+`→hi-hat, `o`→hi-hat aperto; T1+T2→Tom 1, T3+T4→Tom basso; kick `x` (hi-hat col piede) ignorato.
Con `Div=48` la griglia di ogni battuta è scelta da `autoRes()` (16 se possibile, poi 12, 24, 48).
Nota: Groove Scribe carica al massimo 10 battute per link (`constant_MAX_MEASURES`), qui il limite è 32 per link importato.

## Spartito (tolto per ora)

Su richiesta lo spartito (vista "Spartito", notazione ABC disegnata con abcjs) è stato **tolto**: c'è solo la griglia.
Il codice (`buildABC()`, `beatABC()`, `measureABC()`, `drawStaff()`) è nella cronologia git fino al commit `2ac7ff8`.
Per rimetterlo: ripristinare quel codice e il segnaposto `<!--ABCJS-->` nell'`<head>`; `build.py` inlinea di nuovo `vendor/abcjs-basic-min.js`.
Note di allora: voci V1 gambi su (piatti, rullante, tom 1) e V2 gambi giù (cassa `F`, tom basso `A`); crash `a`, hi-hat `g`, ride `f` con `!style=x!`,
tom 1 `e`, rullante `c`; accento = annotazione `"^>"` (non `!>!`), hi-hat aperto `"^o"`.

## Griglia sul telefono

La griglia non deve mai scorrere in orizzontale (mentre suona non si può scorrere col dito).
`render()` misura la larghezza (`contentWidth()`) e per ogni battuta sceglie quanti quarti mettere per riga (4, 2 o 1, `.line`)
in modo che ogni colonna sia almeno 16px in ascolto e 25px in modifica; i cerchi si restringono (`width:min(20px,…)`).
Quando va a capo: linea tratteggiata tra i pezzi e numero del quarto (`.bnum`) sopra ogni quarto. Su schermi stretti (< 560px) etichette più piccole (classe `narrow`). Al cambio di larghezza (rotazione) si ridisegna.

## Audio

Web Audio, suoni **sintetizzati** (oscillatori + rumore filtrato, oggetto `SND`), nessun campione audio.
Scheduler a 48 step per battuta (`stepDur = 60/bpm/12`), look-ahead 120 ms. Play generale, menu "Suona" (tutto o una parte) e tasto ▶ per ogni parte (`secplay`), loop opzionale, volume batteria.
`playPart` = cosa sta suonando. Il ▶ di una parte **non** cambia il menu "Suona": il Play in alto suona sempre quello che c'è nel menu (di base Tutto, dall'inizio).

## Decisioni già prese con l'utente

- Niente caricamento della canzone sotto la batteria (c'era, è stato tolto su richiesta). Le canzoni non vanno mai incluse (copyright).
- Piatti su tre righe separate (Crash / Ride / Hi-hat) invece di una riga unica.
- Hosting: **GitHub Pages**, repo pubblico, `index.html` nella root, deploy da branch `main`. Cambiare nome utente/repo rompe i link già inviati.
- Web app, non app nativa da store.
- Pulsanti di condivisione: solo "Condividi" (link) e "Salva file di backup". Tolti "Salva per studenti", "Condividi file" e "Salva bozza modificabile".
- Commit: direttamente su `main`, messaggi in inglese e brevissimi, senza nomi di persone né riferimenti a IA/assistenti.

## Idee possibili (non richieste finora)

Metronomo/count-in, sticking (R/L), tempi diversi dal 4/4, ripetizioni/ritornelli, libreria di esercizi con account
(richiederebbe un backend, es. Supabase), campioni audio reali, stampa/PDF, rimettere lo spartito.

## Come verificare a mano

Aprire `index.html` in Chrome (anche emulazione mobile 412px). Per testare i link serve un server: `python3 -m http.server` nella cartella e aprire `http://localhost:8000/`.
