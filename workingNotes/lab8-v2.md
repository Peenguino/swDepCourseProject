# Lab 8 – v2 Security & Quality (interventi dopo la baseline)

Confronto con la [baseline](lab8-baseline.md). Export sintetici in [`lab8-v2/`](lab8-v2/).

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
