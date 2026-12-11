# Lab 8 – Baseline (v1) Security & Quality

Prima esecuzione della pipeline con GitGuardian, Snyk e SonarQube Cloud integrati (commit `3a4fe130`, 2026-12-10).
Export sintetici (conteggi e criticità) in [`lab8-baseline/`](lab8-baseline/).

| Tool | Esito CI | Risultato | Export |
|---|---|---|---|
| CI Pipeline (run [48532872527](https://github.com/Peenguino/swDepCourseProject/actions/runs/48532872527), attempt 2) | ❌ failure | `test` ✅, `quality` ✅, `security` ❌ (Snyk: vulnerabilità ≥ high) | [ci-run.json](lab8-baseline/ci-run.json) |
| GitGuardian | ✅ passed | CI: 0 segreti nel push · storico: 1 incidente High (falso positivo) | [gitguardian.json](lab8-baseline/gitguardian.json) |
| Snyk | ❌ failed (exit 1) | **76 vulnerabilità ≥ high** (22 critical, 54 high), tutte nel backend | [snyk.json](lab8-baseline/snyk.json) |
| SonarQube Cloud | ✅ passed | Quality gate **OK**, Reliability **E** (66 bug) | [sonarcloud.json](lab8-baseline/sonarcloud.json) |

## GitGuardian

- Lo step `ggshield secret scan ci` è passato: nessun segreto nel commit pushato.
- In CI ggshield controlla **solo i commit del push**, non lo storico del repo. La baseline completa viene dalla scansione storica della dashboard GitGuardian (app GitHub).
- **Scansione storica: 1 incidente**, `#42972324`.
  - Detector "Username Password", severità **High**, stato *Triggered*.
  - Tag: *publicly exposed*, *default branch*.
  - Posizione: `docker-compose.yml` righe 23-24, introdotto nel commit `958580e`.
- **Valutazione: falso positivo.**
  - Il valore rilevato come password è il messaggio d'errore dell'interpolazione Compose "variabile obbligatoria" (`docker-compose.yml:24`), che fa fallire Compose se la password del DB non è definita.
  - La password reale è in `.env`, che è in `.gitignore`; nel repo c'è solo `.env.example`.
  - `imaging` è lo username del DB e non è un segreto.
  - Spunto per il report: anche se è un falso positivo, mostra che il detector reagisce allo schema `*_USERNAME` + `*_PASSWORD` vicini.
- **Da fare in v2:**
  - Marcare l'incidente come *Ignore → False positive* nella dashboard.
  - Valutare di rendere esplicito il pattern, ad esempio con un messaggio senza `?` attaccato o con `env_file:` al posto delle variabili inline.
- **Evento successivo alla baseline (run [48539699611](https://github.com/Peenguino/swDepCourseProject/actions/runs/48539699611)):**
  - ggshield in CI ha bloccato il push perché la prima versione di questa documentazione citava per esteso la sintassi di interpolazione. In `gitguardian.json` il detector *Generic Password* l'ha letta come `password = msg`: incidente `#42976320`, secondo falso positivo.
  - Effetto a cascata: il job `security` si è fermato, quindi Snyk non è stato eseguito.
  - **Fix:** documentazione riformulata senza la sintassi letterale. Anche questo incidente va marcato *False positive* in dashboard.

## Snyk

### Tentativo 2 (re-run): baseline effettiva

- `snyk monitor` ✅: snapshot caricato sulla dashboard.
- `snyk test --severity-threshold=high` ❌ **exit code 1**. È un fallimento **motivato**: ci sono vulnerabilità sopra la soglia.
- **2 progetti testati, 76 issue aperte:** 22 CRITICAL e 54 HIGH. Medium e low non compaiono perché sono sotto la soglia.
  - `pom.xml` (libreria commons-imaging): **0** critical/high.
  - `backend/pom.xml` (`imaging-backend`, Spring Boot 3.5.7): **76**.
- **Caso notevole:** `SNYK-JAVA-ORGAPACHECOMMONS-10734078` (Uncontrolled Recursion, HIGH) in `commons-lang3@3.17.0`, corretta nella 3.18.0.
  - La libreria dichiara `commons-lang3` **3.22.0** (`pom.xml`), quindi non è vulnerabile.
  - Il parent `spring-boot-starter-parent:3.5.7` però gestisce `commons-lang3.version=3.17.0`, e il suo `dependencyManagement` **declassa** la dipendenza transitiva nel backend. Verificato con `mvn dependency:tree`: `imaging-backend > commons-imaging > commons-lang3:3.17.0`.
  - Il backend reintroduce quindi una vulnerabilità che la libreria aveva già evitato.
- **Dependabot non lo vede:** il gate Dependabot della stessa pipeline è passato con 0 alert, mentre Snyk risolve l'albero Maven completo, dipendenze transitive e override del BOM compresi.
- **Ipotesi per la v2:** aggiornare Spring Boot all'ultima patch e/o fare l'override di `commons-lang3.version` nel backend. Il dettaglio di tutte le 76 issue per pacchetto va preso dal log completo o dalla dashboard Snyk.

### Tentativo 1: errore di configurazione

- `snyk monitor` è terminato con **exit code 2**, `SNYK-0005 Authentication error (401 Unauthorized)`. Di conseguenza `snyk test` è stato saltato.
  - Per la CLI Snyk exit 2 indica un errore di esecuzione; le vulnerabilità trovate darebbero exit 1.
- **Causa:** il secret del repository è stato creato come `SYNK_TOKEN` (typo), mentre il workflow legge `SNYK_TOKEN`. La CLI è quindi partita con un token vuoto.
- Questo fallimento **non è un risultato della baseline** ma un errore di configurazione. È comunque un esempio utile per il report: un secret con il nome sbagliato non dà errore in GitHub e si scopre solo a runtime.
- **Fix:** creare il secret `SNYK_TOKEN` con lo stesso valore, eliminare `SYNK_TOKEN` e rilanciare il workflow (*Re-run jobs*). I conteggi delle vulnerabilità di Snyk si aggiungono dopo il re-run.

## SonarQube Cloud

- **Quality gate: OK.** Il gate "Sonar way" valuta solo il *new code*; nella prima analisi il new code è quasi vuoto, quindi passa.
- **Overall code:** 31.5k ncloc, coverage 90.7% (da JaCoCo), duplicazioni 2.4%, debito tecnico 50 min.
- **Rating:** Reliability **E**, Security A, Maintainability A, Security Review A.
- **72 issue:** 66 bug e 6 code smell, nessuna vulnerabilità e nessun security hotspot.
  - Per severità: 7 BLOCKER, 50 CRITICAL, 15 MAJOR.
- **Concentrazione:**
  - 49 issue sono della regola `java:S2390` (una classe padre che, durante l'inizializzazione, usa una propria sottoclasse) in `formats/tiff/fieldtypes`.
  - 11 issue sono di `java:S9354`.
  - Quasi tutte stanno nella libreria commons-imaging (`src/`): 1 nel backend e 1 nel frontend.
- **Rating E:** dipende dalla presenza di bug BLOCKER e non dal loro numero. È il primo punto da analizzare per la v2.
