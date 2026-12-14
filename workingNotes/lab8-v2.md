# Lab 8 – v2 Security & Quality (interventi dopo la baseline)

Confronto con la [baseline](lab8-baseline.md). Export sintetici in [`lab8-v2/`](lab8-v2/).

## Riepilogo baseline → v2

| Tool | Metrica | Baseline (`3a4fe130`) | v2 (`d7930d4c`) | Export v2 |
|---|---|---|---|---|
| CI | Esito pipeline | ❌ failure (Snyk) | ✅ success | [ci-run.json](lab8-v2/ci-run.json) |
| Snyk | Vulnerabilità ≥ high | 76 (22 critical, 54 high) | **0** (1 ignorata con scadenza) | [step 3](lab8-v2/snyk-step3-policy-ignore.json) |
| GitGuardian | Incidenti aperti | 1 | **0** (2 falsi positivi, nessun segreto reale) | [gitguardian.json](lab8-v2/gitguardian.json) |
| SonarQube Cloud | Reliability | E | **A** | [sonarcloud.json](lab8-v2/sonarcloud.json) |
| SonarQube Cloud | Issue aperte | 72 (7 BLOCKER, 50 CRITICAL, 15 MAJOR) | **0** (19 corrette, 53 accettate) | [sonarcloud.json](lab8-v2/sonarcloud.json) |
| SonarQube Cloud | Coverage / duplicazioni | 90.7% / 2.4% | 90.7% / 2.4% | [sonarcloud.json](lab8-v2/sonarcloud.json) |

Security e Maintainability erano già A nella baseline e lo sono rimaste.

## Snyk: percorso di remediation

| Step | Intervento | Run | Critical | High | Totale ≥ high | Export |
|---|---|---|---|---|---|---|
| Baseline | Spring Boot 3.5.7 | [48532872527](https://github.com/Peenguino/swDepCourseProject/actions/runs/48532872527) | 22 | 54 | 76 | [snyk.json](lab8-baseline/snyk.json) |
| 1 | Boot 3.5.16 (ultima patch 3.5.x) + override `commons-lang3.version=3.22.0` | [48772669841](https://github.com/Peenguino/swDepCourseProject/actions/runs/48772669841) | 14 | 31 | 45 | [snyk-step1-boot-3.5.16.json](lab8-v2/snyk-step1-boot-3.5.16.json) |
| 2 | Migrazione major a Spring Boot 4.2.0 + override `postgresql.version=42.7.15` e `glassfish-jaxb.version=4.0.10` | [48777061577](https://github.com/Peenguino/swDepCourseProject/actions/runs/48777061577) | 0 | 1 | 1 | [snyk-step2-boot-4.2.0.json](lab8-v2/snyk-step2-boot-4.2.0.json) |
| 3 | Ignore motivato di `jaxb-core` 4.0.10 in `backend/.snyk` (ritardo del database Snyk) | [48778640001](https://github.com/Peenguino/swDepCourseProject/actions/runs/48778640001) | 0 | 0 | **0** (1 ignored) | [snyk-step3-policy-ignore.json](lab8-v2/snyk-step3-policy-ignore.json) |

### Step 1: aggiornamento di patch (−31: −8 critical, −23 high)
- L'aggiornamento di patch ha chiuso 31 vulnerabilità, tra cui quella di `commons-lang3`, che il BOM di Spring Boot riportava a una versione vulnerabile.
- Le 45 vulnerabilità rimaste si dividono così:
  - **28** (10 critical) sono risolvibili su Boot 3.5 forzando le versioni patch: postgresql, tomcat, jackson, logback.
  - **16** (4 critical) si risolvono **solo** su Spring Framework 7 / Boot 4: spring-web/webmvc/beans/expression/core, spring-boot-actuator/autoconfigure, micrometer. La linea 3.5 non riceve più queste correzioni.
  - **1** non ha nessuna correzione disponibile: `jaxb-core` (XXE, via Hibernate).
- **Decisione:** gli override sul gruppo da 28 non bastano, perché le 4 critical sulla linea 3.5 resterebbero comunque senza correzione. Abbiamo quindi scelto la migrazione major a Boot 4. Il backend è un'app "dummy" che serve a esercitare la libreria commons-imaging, quindi il costo della migrazione è contenuto.
- Nello stesso run GitGuardian è passato, dopo la correzione del falso positivo autoinflitto (vedi la baseline).

### Step 2: migrazione major Spring Boot 3.5.16 → 4.2.0

**Versioni risultanti:**

| Componente | Prima | Dopo |
|---|---|---|
| Spring Framework | 6.2.19 | 7.1.0 |
| Tomcat | 10.1.55 | 11.0.27 |
| Hibernate | 6.6 | 7.4.15 |
| Jackson | 2.21.4 (`com.fasterxml`) | 3.1.8 (`tools.jackson`) |
| logback | 1.5.34 | 1.6.6 |
| micrometer | 1.15.12 | 1.18.0 |
| PostgreSQL | 42.7.11 | 42.7.15 |
| JAXB (`jaxb-core`, via Hibernate) | 4.0.9 | 4.0.10 |

**Override `postgresql.version=42.7.15`:** Boot 4.2.0 gestisce la 42.7.14, ma 7 issue Snyk (4 critical) sono corrette solo dalla 42.7.15.

**Modifiche incompatibili (breaking) incontrate e come sono state risolte:**
1. **`TestRestTemplate` rimosso da `spring-boot-test`.**
   - Errore di compilazione: `package org.springframework.boot.test.web.client does not exist`.
   - In Boot 4 la classe è stata spostata nel modulo `spring-boot-resttestclient` e richiede anche `spring-boot-restclient`. `@AutoConfigureTestRestTemplate` risulta già *deprecated for removal*.
   - **Soluzione:** il test di integrazione è stato riscritto con **`RestTestClient`** (Spring Framework 7) + `@AutoConfigureRestTestClient`. Le asserzioni restano le stesse (CRUD, conversione PNG, health).
2. **`@SpringBootTest` non registra più il client HTTP di test in automatico.** Serve l'annotazione esplicita `@AutoConfigureRestTestClient`.
3. **Costanti `HttpStatus` deprecate in Spring 7:**
   - `PAYLOAD_TOO_LARGE` → `CONTENT_TOO_LARGE`
   - `UNPROCESSABLE_ENTITY` → `UNPROCESSABLE_CONTENT`
   - I nomi seguono RFC 9110; i codici HTTP non cambiano (413, 422) e restano invariati anche per i client.
4. **Starter deprecato:** `spring-boot-starter-web` → `spring-boot-starter-webmvc`.
5. **Falso allarme durante la migrazione:** la build incrementale lasciava classi di test compilate con Spring 6, che a runtime davano `NoSuchMethodError`. Con `mvn clean` sono sparite.

**Nessuna modifica necessaria** a codice applicativo MVC/JPA/validazione, entità `jakarta.persistence` e `application.yml`.

**Verifica locale:** `mvn -f backend/pom.xml clean verify` → 28/28 test, gate JaCoCo rispettati, nessun warning di deprecazione.

**Caso `jaxb-core` (SNYK-JAVA-ORGGLASSFISHJAXB-20883142, CVE-2026-92877, XXE, high):**
- **Posizione:** dipendenza transitiva di runtime, `spring-boot-starter-data-jpa > hibernate-core > jaxb-runtime > jaxb-core`. Hibernate la usa per leggere i file di mapping XML.
- **Cosa diceva Snyk:** `fixedIn = []`, intervallo vulnerabile `[4.0.0-M4,]`, cioè nessuna correzione disponibile.
- **Cosa abbiamo verificato a mano:**
  - `jaxb-core` **4.0.10** è uscita su Maven Central il 10/12/2026 alle 23:58 GMT, poche ore prima dello scan.
  - Confrontando `XmlFactory.java` nei tag `4.0.9-RI` e `4.0.10-RI`: la 4.0.10 aggiunge `disallow-doctype-decl` e disattiva entità esterne generali/parametriche e caricamento di DTD esterne. È esattamente il difetto descritto da Snyk.
  - Il database Snyk non registrava ancora la correzione.
- **Esposizione reale bassa** già prima: il backend non usa JAXB né XML (nessun `jakarta.xml.bind` né `orm.xml`, API solo multipart/JSON).
- **Fix:** override `glassfish-jaxb.version=4.0.10`. Test 28/28 verdi.
- **Fallback:** se Snyk segnalasse ancora la 4.0.10 per ritardo del suo database, la si ignorerebbe in `.snyk` con scadenza breve e motivazione "fix verificato nel sorgente upstream".
- **Lezione per il report:** un tool SCA è affidabile quanto il suo database di vulnerabilità. La verifica manuale ha trovato una correzione che il tool non conosceva ancora.

**Risultato in CI (run [48777061577](https://github.com/Peenguino/swDepCourseProject/actions/runs/48777061577)):**
- Da 45 a **1** issue (−14 critical, −30 high). Rispetto alla baseline: 76 → 1.
- L'unica rimasta è proprio `jaxb-core@4.0.10`: l'advisory Snyk è ancora `[4.0.0-M4,]` con `fixedIn = []`. Questo conferma il ritardo del database.

### Step 3: ignore motivato in `.snyk`
- Creato `backend/.snyk`: è il file di policy che Snyk legge dalla cartella del manifest quando si usa `--all-projects`.
- L'ignore di `SNYK-JAVA-ORGGLASSFISHJAXB-20883142` riporta:
  - la motivazione completa: fix verificato nel sorgente upstream, ritardo del database, esposizione bassa;
  - una **scadenza breve** (2027-01-11). Dopo quella data Snyk torna a segnalarla, e si verifica se l'advisory è stato aggiornato.
- Non è un "ignore perché non c'è fix": la versione corretta è già in uso, e l'ignore copre solo l'errore del database del tool.

**Risultato in CI (run [48778640001](https://github.com/Peenguino/swDepCourseProject/actions/runs/48778640001)):**
- `snyk test` ✅: 0 issue ≥ high e 1 ignorata tramite policy. **Pipeline completamente verde** (test, security, quality) per la prima volta dall'introduzione dei tre tool.
- **Percorso complessivo:** 76 → 45 → 1 → 0 vulnerabilità ≥ high (critical 22 → 14 → 0 → 0).
- **Promemoria:** l'ignore scade il **2027-01-11**. Prima di quella data va verificato se l'advisory Snyk riconosce 4.0.10 come fix; in quel caso si rimuove l'ignore.

## SonarQube Cloud: percorso di remediation

| Step | Intervento | Reliability | Aperte | BLOCKER | CRITICAL | MAJOR |
|---|---|---|---|---|---|---|
| Baseline | Prima analisi in CI | E | 72 | 7 | 50 | 15 |
| 1 | 3 BLOCKER corretti (`ca6420a2`) | D | 69 | 4 | 50 | 15 |
| 2 | 4 `S1845` accettate | D | 65 | 0 | 50 | 15 |
| 3 | 16 bug corretti (`d7930d4c`) e 49 `S2390` accettate | **A** | **0** | 0 | 0 | 0 |

**Attenzione nel report:** il passaggio a 0 issue non è tutto merito di correzioni. Delle 72 issue, **19 sono corrette nel codice** e **53 accettate** con motivazione. Senza gli Accept delle `S2390` (CRITICAL) la Reliability sarebbe rimasta D.

### Corrette nel codice (19)

| Regola | N. | Dove | Correzione |
|---|---|---|---|
| `S2095` (BLOCKER) | 1 | `T4AndT6Compression` | Stream di output spostato nel try-with-resources |
| `S2387` (BLOCKER) | 1 | `DataReaderStrips` | Rimosso il campo che duplicava quello ereditato |
| `S2187` (BLOCKER) | 1 | `ApacheImagingSpeedAndMemoryTest` | Rinominata in `...Demo`: era un esempio con `main`, non un test |
| `S9130` (CRITICAL) | 1 | `RgbeInfo` | **Bug reale**, vedi sotto |
| `S2259` | 2 | `XpmImageParser`, `ImageDump` | **Bug reale** nel primo, controllo difensivo sul `null` nel secondo |
| `S9354` | 11 | 6 comparatori/`compareTo` | `Integer.compare` al posto della sottrazione (overflow), stesso ordinamento |
| `S6218` | 1 | `ImageService.PngImage` (backend) | `equals`/`hashCode`/`toString` sul contenuto dell'array |
| `S9383` | 1 | `frontend/app.js` | `void loadImages()`: la funzione gestisce già i propri errori |

### I due bug reali trovati da Sonar
Entrambi riguardano file **troncati**, cioè input non fidato per una libreria di parsing:
- **RGBE:** `read()` restituisce -1 a fine file e il valore veniva convertito in byte senza controllo. Un file incompleto era **accettato in silenzio**, con i byte mancanti riempiti a `0xFF`. Ora dà `ImagingException`. Lo stesso difetto era presente anche nel ramo delle sequenze ripetute, che Sonar non segnalava: trovato leggendo il codice.
- **XPM:** a fine file il tokenizer restituisce `null` e il parser dava `NullPointerException`. Ora dà `ImagingException`, l'errore previsto dall'API.

**Prova:** i 5 casi di test sui file troncati (2 RGBE, 3 XPM) sono stati eseguiti prima della correzione e **fallivano tutti**. I 1805 test esistenti non coprivano questi casi, nonostante la coverage al 90.7%.

### Accettate (53)
- **`S2390` ×49 (CRITICAL), tutte in `AbstractFieldType`:** è una sola scelta di design segnalata 49 volte. La classe padre espone le proprie sottoclassi come costanti pubbliche statiche. Spostarle romperebbe l'API pubblica. Il rischio è un deadlock teorico se padre e sottoclasse vengono inizializzati da thread diversi; non è mai stato osservato nel progetto, ma resta un **rischio residuo**.
- **`S1845` ×4 (BLOCKER):** il campo pubblico `name` di quattro enum si confonde con `Enum.name()`. Rinominarlo romperebbe la compatibilità per chi usa la libreria.

### Verifica
- Libreria: 1811 test, 0 falliti, 7 saltati (erano 1805). Backend: 29 test, 0 falliti (erano 28). Gate JaCoCo rispettati.
- `frontend/app.js` non ha test automatici.
- CI: run [49266711907](https://github.com/Peenguino/swDepCourseProject/actions/runs/49266711907) tutto verde. Quality gate OK, coverage sul nuovo codice 92.0% (soglia 80%).

## GitGuardian: esito finale
- **2 incidenti, 0 segreti reali.** Entrambi marcati *Ignored: not a secret (false positive)* in dashboard.
  - `#42972324`: messaggio d'errore dell'interpolazione Compose in `docker-compose.yml`.
  - `#42976320`: la nostra documentazione del primo incidente, che ne citava la sintassi. Ha bloccato la CI e saltato lo scan Snyk.
- La password reale è sempre rimasta fuori dal repository, in `.env` (in `.gitignore`).

## Spunti per `Security_and_Quality.md`
1. **I tool si completano:** Dependabot dava 0 alert mentre Snyk trovava 76 vulnerabilità ≥ high, perché analizza anche le dipendenze transitive e gli override del BOM.
2. **Coverage alta non vuol dire assenza di bug:** 90.7% di coverage, e l'analisi statica ha comunque trovato due difetti reali sui file troncati.
3. **I risultati vanno valutati, non solo azzerati:** falsi positivi (GitGuardian), database in ritardo (Snyk e `jaxb-core` 4.0.10), scelte di design da accettare (Sonar).
4. **Le eccezioni vanno motivate e, dove possibile, a scadenza:** `.snyk` scade il 2027-01-11, gli Accept di Sonar hanno un commento.
5. **Un controllo bloccante può nasconderne un altro:** il falso positivo di GitGuardian ha impedito a Snyk di girare.

## Verifica con Docker Compose (14/12/2026)
- Eseguita a mano in locale dopo la migrazione a Boot 4: `docker compose up --build -d` con PostgreSQL 17 reale (i test automatici usano H2).
- **Esito:** `db`, `backend` e `frontend` tutti **healthy**. L'health check del backend include la connessione al database.
