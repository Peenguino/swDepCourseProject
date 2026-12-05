# Security notes (lab 7) — appunti per `security.md`

## Configurazione (stato attuale)
- **CodeQL**: `.github/workflows/codeql-analysis.yml`, linguaggio `java`, suite `security-and-quality`, JDK 21.
  Build in due passi: `mvn install -DskipTests` (libreria) + `mvn -f backend/pom.xml compile` (backend),
  così vengono analizzati sia la libreria sia il backend. Trigger: push e PR su `master`.
- **CI** (`ci.yml`): job `security` con `needs: test` → CodeQL + "Check for Dependabot alerts".
  Quality gate: se ci sono alert Dependabot aperti (`?state=open`) il job fallisce, quindi
  la CI fallisce e `docker-build.yml` (che parte solo dopo CI verde su push) non pubblica l'immagine.
- **Token per Dependabot**: fine-grained PAT, secret di repository `DEPENDABOT_TOKEN`.
  - Il `GITHUB_TOKEN` non ha un permesso per gli alert Dependabot (`security-events` copre solo code scanning) → 403.
  - Privilegio minimo: permesso "Dependabot alerts: Read-only", solo questa repo, con scadenza.
  - Lo step gira solo su `push`: nelle PR da fork/Dependabot i secret non vengono passati.
- **Dependabot** (`.github/dependabot.yml`): `maven` settimanale (max 10 PR aperte), `github-actions` trimestrale.
  Gli alert e le security update PR coprono anche manifest non configurati (es. pip).

## Dependabot alerts — triage
Tutti gli alert trovati (aperti ~2026-12-03, appena attivato Dependabot) riguardano
`workingNotes/benchmarking/S3/requirements-cpu.txt`, dipendenze dirette pip.

| # | Severità | Pacchetto | Descrizione |
|---|---|---|---|
| 6 | Critical | torch | `torch.load` con `weights_only=True` → RCE |
| 13 | High | torch | RCE tramite checkpoint non fidati |
| 3 | High | torch | heap buffer overflow |
| 2 | High | torch | use-after-free |
| 1 | Moderate | scikit-learn | sensitive data leakage |
| 5 | Moderate | torch | improper resource shutdown/release |
| 10 | Moderate | torch | memory corruption in `unpack_sequence` |
| 8 | Moderate | torch | memory consumption in `pad_packed_sequence` |

#4, #7, #9, #11, #12: Low (torch). Totale: 1 Critical, 3 High, 4 Moderate, 5 Low.

### Contesto
- I benchmark del progetto sono **JMH** (Java, via Maven) su libreria e backend: non dipendono da questo file.
- Il file descrive il venv **Python 3.9** del servizio **JPT di AMBER** (modello `oscnn`, dynamic halt),
  eseguito solo in locale su `localhost:5001` durante i benchmark S3. `run_jpt.py` importa `torch` solo per questo.
- Non fa parte del backend né dell'immagine Docker; carica solo il modello fornito da AMBER, non file esterni non fidati.

### Decisione: opzione A — dismiss motivato (2026-12-04)
- Chiuse senza merge le PR Dependabot #2 (torch 2.0.1+cpu → 2.13.0) e #1 (scikit-learn 1.2.2 → 1.5.0).
- Motivo: le versioni sono fissate per riproducibilità dei benchmark. L'aggiornamento probabilmente
  non è installabile nel venv Python 3.9 (non verificato) e insieme a `numpy==1.24.3` / `tensorflow==2.13.0`
  renderebbe il file non più rappresentativo dell'ambiente usato per le misure.
- Alternative scartate: B (merge delle PR: alert chiusi ma ambiente non ricreabile),
  C (aggiornare tutto l'ambiente e rifare le misure: troppo costoso, cambia la baseline).
- Azione futura: se il benchmark S3 verrà rifatto, aggiornare l'intero ambiente (Python + pacchetti) in modo coerente.

### Testo per il dismiss (da incollare su GitHub)
Motivo: **Vulnerable code is not actually used** (oppure *Tolerable risk*).

> Dev-only dependency of the AMBER/JPT helper service used for local JMH benchmarking (workingNotes/benchmarking/S3). Not part of the backend or the Docker image; runs only on localhost and loads only the model bundled with AMBER, no untrusted input. Versions are pinned for benchmark reproducibility. Will be upgraded if the benchmark is re-run.

## Code scanning (CodeQL) — triage (2026-12-04)
Prima scansione: **133 alert aperti**, di cui **6 di sicurezza** (4 High, 2 Medium); il resto qualità
(Error/Warning/Note), quasi tutti nel codice upstream di Apache Commons Imaging (`src/`).
Primo run CI dopo l'attivazione: CodeQL ok, step Dependabot fallito con "Found 13 open Dependabot alerts!"
(conferma che il PAT funziona e che il quality gate blocca la pipeline).

| # | Sev. | Regola | File | Esito |
|---|---|---|---|---|
| 5 | High | narrow vs wide type in loop | `TiffReader.java:369` | **Corretto**: contatore `int` vs `entryCount` letto a 8 byte da file BigTIFF (input non fidato) → overflow / ciclo anomalo. Contatore portato a `long` |
| 3, 4 | High | idem | `RationalNumber.java:71` | **Dismiss – False positive**: nessun contatore, confronto di `long` con `Integer.MAX_VALUE` |
| 6 | High | idem | `ImageAsserts.java:40` (test) | **Dismiss – Used in tests** |
| 1, 2 | Medium | workflow senza `permissions` | `ci.yml`, `docker-build.yml` | **Corretto**: `permissions: contents: read` a livello di workflow (privilegio minimo per `GITHUB_TOKEN`; il job `security` mantiene i suoi) |
| 7, 8 | Note | useless parameter | `backend/.../ApiExceptionHandler.java:23,28` | **Corretto**: rimossi parametri non usati (tipo già nell'`@ExceptionHandler`) |
| ~125 | qualità | varie | `src/` upstream | **Dismiss – Won't fix**: codice upstream fuori scope, non problemi di sicurezza. Da guardare prima: 3 "Array index out of bounds" (Error) in IptcParser, PackBits, ImageBuilder |

Altro: CodeQL Action aggiornata da `@v3` a `@v4` (v3 deprecata a dicembre 2026) in entrambi i workflow.
Verifica: `mvn clean install jacoco:report` (libreria) e `mvn -f backend/pom.xml verify` (backend, 26 test) passano in locale.
TODO: conteggio esatto per severity (Error/Warning/Note) e verifica che gli alert corretti si chiudano dopo il push.

### Analisi dei workflow (`actions`) — aggiunta dopo
- `codeql-analysis.yml`: `languages: java, actions` (category automatica per linguaggio). Primo run fallito per
  `429 Too Many Requests` da Maven Central (rate limit sul runner), ok al re-run.
- La nuova analisi ha trovato 5 alert **actions/unpinned-tag** (Medium, #134–#138) in `docker-build.yml`:
  action Docker di terze parti referenziate con tag mutabili (`@v3`, `@v5`, `@v6`) → rischio supply chain
  (il job ha le credenziali Docker Hub). **Corretti**: pin al commit SHA con commento versione
  (setup-qemu v3.7.0, setup-buildx v3.12.0, login v3.7.0, metadata v5.10.0, build-push v6.19.2),
  stesso codice di prima. Dependabot (`github-actions`) continua ad aggiornare gli SHA.
- #1 e #2 (permissions) non si chiudevano: erano stati trovati dal **Default setup** iniziale (commit 837a2646,
  linguaggi java-kotlin, javascript-typescript, python, actions), che non gira più. La nuova analisi
  advanced non li rileva più (correzione confermata) → configurazioni stale eliminate da Tool status.

### Alert di qualità della libreria (125 aperti dopo le correzioni sopra)
Conteggi: **3 Error, 23 Warning, 99 Note** (= 125). Regole principali:
- Error: *Array index out of bounds* (3)
- Warning: *Useless comparison test*, *Result of multiplication cast to wider type*
- Note: *Confusing overloading of methods*, *Spurious Javadoc @param tags*, *Useless parameter*, *Chain of 'instanceof' tests*

I 3 Error (parsing di input esterno, i più rilevanti):
- #125 `ImageBuilder.setRgb` → **Corretto**: guardia `index > data.length` (off-by-one, nessun controllo su
  indici negativi) → `index < 0 || index >= data.length`. Aggiunto test di regressione
  `ImageBuilderTest.testSetRgbRejectsOutOfRangeIndex`. Build libreria: 1680 test, 0 falliti.
- #126 `PackBits.java:121`, #127 `IptcParser.java:264` → **Dismiss – Won't fix**: lettura oltre la fine su
  file troncati/malformati; in Java produce `ArrayIndexOutOfBoundsException` (nessuna corruzione di memoria),
  impatto massimo = richiesta fallita con errore generico. Codice upstream.
- Restanti 122 (Warning/Note) → **Dismiss – Won't fix** in blocco: codice upstream, findings di qualità.

## Metriche da raccogliere
- Dependabot: numero alert per severità (sopra), data apertura → data dismiss (time to remediate).
- Code scanning: numero alert per severità — TODO.
- Secret scanning: numero alert — TODO.

## Esclusione dell'ambiente benchmark dai check (2026-12-05)
- Auto-triage rule di repository (Settings → Advanced Security → Dependabot rules): manifest path
  `workingNotes/benchmarking/S3/requirements-cpu.txt` → Dismiss indefinitely (alert attuali e futuri).
- CI (`ci.yml`): lo step Dependabot conta solo gli alert aperti con `manifest_path` fuori da `workingNotes/benchmarking/`.
- `exclude-paths` in dependabot.yml scartato: vale solo per le version updates, non per gli alert.
- Argomentazione nella sezione 3 di security.md (rischio accettato, mai in produzione, solo locale).
