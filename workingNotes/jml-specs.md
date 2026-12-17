# Specifiche JML e verifica formale (appunti per il Lab 5)

Note di lavoro da cui partire per scrivere `verification.md` (massimo 5.000 caratteri).
Le specifiche sono commenti `/*@ ... @*/` e `//@`. Le uniche due modifiche al codice Java sono workaround per bug di OpenJML, con comportamento identico (vedi Setup, punto 5). Build e test restano verdi.

**Stato della checklist della guida**
- [x] OpenJML installato e configurato (sezione *Setup run openjml*)
- [x] Componenti verificabili identificati (*Classi specificate*)
- [x] Precondizioni, postcondizioni e invarianti aggiunti
- [~] ESC: run 1 su 6 classi; run 2 fatto su `SimplePalette`, `Allocator` e `RationalNumber`; `ImageService` corretto ma non rieseguito (strada b)
- [x] RAC: libreria (52 scenari) e backend (run 1: 38 scenari, run 2: 39) eseguiti e analizzati; log in `workingNotes/rac/`
- [~] `reports/verification.md`: scritta la parte statica (circa 3.350 caratteri su 5.000), linkato dal `README.md`; manca il commit

## Classi specificate

| # | Classe | Modulo | Modalità prevista | Cosa contiene |
|---|---|---|---|---|
| 1 | `org.apache.commons.imaging.common.RationalNumber` | libreria | ESC + RAC | 3 invarianti, 3 costruttori, `factoryMethod`, `gcd` (ricorsivo, `measured_by`), `valueOf`, `negate` (3 casi), `doubleValue`/`intValue`/`longValue` `spec_pure` |
| 2 | `org.apache.commons.imaging.common.Allocator` | libreria | ESC + RAC | `check(int)`, `check(int,int)`, `check(long,int)`, `checkByteArray`, `byteArray(int)`, `byteArray(long)`, `intArray`: `normal_behavior` / `exceptional_behavior` |
| 3 | `org.apache.commons.imaging.palette.SimplePalette` | libreria | ESC + RAC | invariante, costruttore (copia difensiva + NPE), `getEntry`, `getPaletteIndex` con **loop invariant** e `decreases`, `length` |
| 4 | `org.apache.commons.imaging.internal.SafeOperations` | libreria | ESC (attesi limiti) + RAC | `add`: 3 casi (somma, IAE, ArithmeticException), con `\sum` e `\bigint` |
| 5 | `org.apache.commons.imaging.PixelDensity` | libreria | **solo RAC** | 2 invarianti (unità ammesse, densità ≥ 0), 4 factory, costruttore privato, getter e `is*` pure, 6 conversioni con `requires !isUnitless()` |
| 6 | `it.course.imaging.image.ImageAsset` | backend | ESC + RAC | 8 invarianti (rispecchiano i vincoli `@Column`), costruttore, `onCreate`/`onUpdate`, 12 getter `spec_pure`, 2 setter |
| 7 | `it.course.imaging.image.ImageService` | backend | opzione A: soprattutto RAC | invariante sui collaboratori, model method `isNotBlank`/`isTrimmed`, specifiche leggere su tutti i metodi pubblici + `getAsset` e `deleteQuietly` |

**Specifiche di supporto**, aggiunte dopo la prima esecuzione di ESC (vedi *ESC Risultati e Fix*):
- `palette.Palette`: il contratto di `getEntry` e `length`.
- `ImagingRuntimeException` e `common.AllocationRequestException`: costruttori `pure`.

Escluse, con motivazione:
- `ImageController` e `ApiExceptionHandler`: sono controller, come indica la guida.
- Parser e `BinaryFunctions`: dipendono dall'I/O.
- `ColorConversions`: fa troppi calcoli in double.
- `ByteConversions`: è lunga e ripetitiva.

## Scelte di specifica da ricordare nel report
- **`SafeOperations.add`:** la precondizione chiede che non vada in overflow *nessuna somma parziale*, non solo il totale. `Math::addExact` dentro `reduce` lancia eccezione già con `[MAX_VALUE, 1, -1]`, anche se il totale ci starebbe.
- **`Allocator.check(int,int)`:** il prodotto viene scritto come `(long) request * elementSize`, così la specifica descrive la dimensione matematica e non quella troncata a int.
- **`RationalNumber.factoryMethod`:** è specificato solo il caso con argomenti nel range int, cioè il percorso esatto. Il percorso con il troncamento (`>>= 1`) volutamente non è specificato.
- **`RationalNumber.valueOf`:** non ha precondizioni, perché la Javadoc lo promette per qualunque double. Se l'invariante si rompe sul risultato, è un bug e non un errore di specifica.
- **`PixelDensity`:** la precondizione `!isUnitless()` sulle conversioni esprime che una densità senza unità non si converte in cm, pollici o metri (il codice dividerebbe per `unitLength == 0`).
- **`ImageAsset`:** gli invarianti sono esattamente i vincoli dello schema DB (lunghezze delle colonne, `nullable = false`). `createdAt` e `updatedAt` sono `nullable` perché vengono valorizzati solo da `@PrePersist`.
- **`ImageService`:** si usa `public behavior` con `signals_only RuntimeException`, perché i 404/400/500 e gli errori del repository sono eccezioni previste. Le postcondizioni dipendono da `repository.save(...)`, che ESC non conosce, quindi sono pensate per RAC. `String.trim()` non è ammesso nelle specifiche, quindi "non vuoto" e "senza spazi ai bordi" sono definiti con due model method basati su `charAt()`.

## Ipotesi prima della verifica (da confermare o smentire con ESC/RAC)
- `RationalNumber.negate()` con `numerator == Integer.MIN_VALUE` e tipo signed: `-numerator` vale 2^31 e viola l'invariante signed (e la precondizione del costruttore privato).
- `RationalNumber.negate()` unsigned, con numeratore piccolo e divisore ≥ 2^31: il risultato è signed ma ha il divisore fuori dal range int.
- `RationalNumber.factoryMethod(Integer.MIN_VALUE, -1)`: dopo la divisione per il gcd il cast `(int) n` riporta a `MIN_VALUE`, quindi la postcondizione "stesso valore" fallisce.
- `RationalNumber.valueOf(NaN)` crea `new RationalNumber(1, 0)`, che viola la precondizione `divisor != 0`. Con valori positivi molto piccoli (< 1/MAX_VALUE), `approx + 1` va in overflow e produce un divisore negativo.
- `Allocator`: `check` accetta richieste negative, quindi `xxxArray(-1)` lancia `NegativeArraySizeException`. → **Confermata da ESC (run 1)**, vedi sotto.
- `SafeOperations.add`: ESC probabilmente non riesce a ragionare su `Arrays.stream(...).reduce(...)`. Lo si dimostra con RAC.
- `ImageAsset()`, il costruttore `protected` richiesto da JPA: lascia i campi `null`, quindi viola gli invarianti e il non_null di default. È un conflitto noto tra framework e Design by Contract.
- `ImageAsset` con titolo > 120 caratteri: il costruttore pubblico non lo controlla. Il vincolo è garantito solo dal controller (`@Size`).
- `ImageService.convertToPng`: `ImagingRuntimeException` (per esempio `AllocationRequestException`) non viene catturata e diventa un 500 generico.
- `ImageService.deleteQuietly`: `Files.deleteIfExists` può lanciare `SecurityException`, che non è catturata, quindi `normal_behavior` potrebbe non essere dimostrabile.

---

# Setup run openjml

Versione: **OpenJML 21.0.29** (`openjml-ubuntu-24.04-21.0.29.zip`), che include il proprio JDK e il solver Z3 5.1.0. Tutti i comandi partono dalla root del repo e vanno lanciati nello **stesso terminale** (le variabili `export` valgono solo lì).

- **Installazione e PATH.** Lo zip è estratto in `~/opt/openjml`, e `~/.bashrc` (riga 15) contiene già l'export del PATH. Contenuto utile della cartella:
  - `openjml`: il tool (modalità `-check`, `-esc`, `-rac`);
  - `openjml-java`: `java` con il runtime JML già incluso, da usare per eseguire le classi RAC;
  - `jmlruntime.jar`: la stessa libreria di runtime, per chi usa il `java` normale;
  - `specs/`: le specifiche JML delle classi del JDK (es. `specs/java/lang/Math.jml`).
  ```bash
  export OPENJML_HOME="$HOME/opt/openjml"   # usata nei comandi RAC
  export PATH="$OPENJML_HOME:$PATH"         # già presente in ~/.bashrc
  openjml --version                         # deve rispondere 21.0.29
  ```
- **Cartella dei log.** L'output di ogni esecuzione serve come evidenza per il report.
  ```bash
  mkdir -p reports/exports/jml-logs
  ```
  Si trova in `reports/` perché lì Apache RAT non richiede l'header di licenza.
- **Compilazione dei progetti** (serve a Maven per risolvere le dipendenze; OpenJML lavora sui sorgenti):
  ```bash
  mvn -o -q compile                     # libreria
  mvn -q -f backend/pom.xml compile     # backend
  ```
- **Classpath delle dipendenze.** Maven scrive in un file l'elenco dei jar da cui dipende ciascun progetto.
  ```bash
  mvn -q dependency:build-classpath -Dmdep.outputFile=target/cp.txt
  mvn -q -f backend/pom.xml dependency:build-classpath -Dmdep.outputFile=target/cp.txt
  export LIB_DEPS="$(cat target/cp.txt)"           # commons-io, commons-lang3 (+ jar di test, innocui)
  export BE_DEPS="$(cat backend/target/cp.txt)"    # Spring, JPA, Jakarta Validation, commons-imaging
  ```
  - Va lanciato **senza `-o`**: il plugin `dependency` non era nella cache locale.
  - `mvn clean` cancella `target/cp.txt`, quindi dopo un clean il comando va ripetuto.
- **Regola del classpath.** In `-cp` vanno **solo i jar delle dipendenze**; le classi del progetto arrivano da `-sourcepath`, dove OpenJML legge anche il JML delle classi usate. Se in `-cp` c'è `target/classes`, javac carica il bytecode (più recente del sorgente), che non ha JML. Il risultato è un crash interno di OpenJML (`NullPointerException ... cspecs.javaDecl is null`), getter `pure` visti come non puri ed errori di tipo falsi. `--specs-path` non serve: il JML è scritto dentro i `.java`.
- **Type-check** (veloce: controlla solo sintassi e tipi delle specifiche, da lanciare prima di ESC):
  ```bash
  openjml -check -cp "$LIB_DEPS" -sourcepath src/main/java <file.java ...>
  openjml -check -cp "$BE_DEPS" -sourcepath backend/src/main/java <file.java ...>
  ```
- **ESC** (una classe alla volta). `-progress` mostra l'esito metodo per metodo; `tee` salva il log. I log dei run successivi ai fix hanno suffisso `-v2`, così si conserva lo stato prima/dopo.
  ```bash
  openjml -esc -progress -cp "$LIB_DEPS" -sourcepath src/main/java \
    src/main/java/org/apache/commons/imaging/palette/SimplePalette.java 2>&1 | tee reports/exports/jml-logs/esc-SimplePalette.log
  openjml -esc -progress -cp "$LIB_DEPS" -sourcepath src/main/java \
    src/main/java/org/apache/commons/imaging/common/Allocator.java 2>&1 | tee reports/exports/jml-logs/esc-Allocator.log
  # stesso schema per common/RationalNumber.java e internal/SafeOperations.java (PixelDensity: solo RAC)
  openjml -esc -progress -cp "$BE_DEPS" -sourcepath backend/src/main/java \
    backend/src/main/java/it/course/imaging/image/ImageAsset.java 2>&1 | tee reports/exports/jml-logs/esc-ImageAsset.log
  # stesso schema per ImageService.java
  ```
  ESC verifica anche le classi usate dal file che trova in `-sourcepath`: per esempio `Palette` e `ImagingException` compaiono nel riepilogo di `SimplePalette`.
- **RAC**. Si compilano le classi instrumentate in una cartella separata (che deve **esistere già**, altrimenti OpenJML va in crash), poi si esegue un driver mettendo quella cartella **prima** di `target/classes`. I driver e i log RAC stanno in `workingNotes/rac/` (escluso da RAT con `workingNotes/**`).
  ```bash
  mkdir -p target/jml-rac
  openjml -rac --spec-math=safe -d target/jml-rac -cp "$LIB_DEPS" -sourcepath src/main/java <le 5 classi della libreria>
  openjml-java -ea -cp "target/jml-rac:<driver>:target/classes:$LIB_DEPS" LibraryRacDriver 2>&1 | tee workingNotes/rac/rac-library.log
  ```
  - Con le opzioni di default RAC **segnala la violazione e prosegue** (`verify: JML ... is false`), quindi un solo run raccoglie tutte le violazioni; nei driver ogni scenario è in un try/catch per le eccezioni Java.
  - Il `java` di sistema è il 27: per RAC si usa `openjml-java` (JDK 21). Libreria in bytecode 8, backend in 21: entrambi ok.
  - `--spec-math=safe` serve solo per `RationalNumber` (vedi sotto); la libreria si compila tutta con la stessa opzione.

**Problemi incontrati nel setup e come sono stati risolti** (tutti trovati con `openjml -check`):
1. **`target/classes` nel classpath**: il crash e gli errori falsi descritti sopra. Risolto rispettando la regola del classpath.
2. **`pure` → `spec_pure`** sugli override di `Number` (`doubleValue`, `intValue`, `longValue`). OpenJML li dichiara `spec_pure`, e chi li sovrascrive deve essere almeno altrettanto puro. Era un errore di specifica, corretto. I getter di `ImageAsset` usati nelle specifiche sono passati a `spec_pure` per lo stesso motivo.
3. **`String.trim()` non ammesso nelle clausole** ("non-pure method"): sostituito con i model method `isNotBlank`/`isTrimmed` in `ImageService`.
4. **`nullable` sugli array** va scritto `int /*@ nullable @*/ []`, altrimenti l'annotazione si applica al tipo `int` degli elementi.
5. **Due bug di OpenJML 21.0.29**, riprodotti su file minimi con codice Java valido:
   - `static final long X = -1;` → `Initializer does not match compiled value: -1 vs. -1`. Workaround: `-1L` in `RationalNumber.serialVersionUID`, che produce lo stesso bytecode.
   - `Objects.requireNonNull(x, "m").clone()` → OpenJML deduce `T = Object` sulle chiamate generiche concatenate. Workaround: una variabile locale nel costruttore di `SimplePalette`.

   Entrambi i workaround sono stati approvati e commentati nel codice.
6. **Apache RAT** fa fallire la build per ogni file senza header di licenza fuori dalle cartelle escluse (per questo le note sono in `reports/`). `verification.md` nella root richiederà un `<inputExclude>` nel `pom.xml`, come per `README.md`.

---

# ESC Risultati e Fix

**Classificazione usata per ogni avviso:**
- **(S)** errore di specifica: la specifica è sbagliata o troppo forte, e si corregge;
- **(B)** difetto reale del codice: si documenta e non si corregge;
- **(L)** limite dello strumento o delle specifiche JDK di OpenJML: si documenta e la proprietà si verifica con RAC.

## SimplePalette, run 1 (`esc-SimplePalette.log`)
Riepilogo: **Valid 7, Invalid 2**, Skipped 3 (metodi astratti di `Palette`), 12 metodi in totale, 4 verification failures, 6,5 s.

| Metodo | Esito | Avviso | Classe | Analisi |
|---|---|---|---|---|
| `getPaletteIndex` | ✅ | — | — | Loop invariant, `decreases` e le 4 postcondizioni (inclusa "prima occorrenza") dimostrati. |
| `length` | ✅ | — | — | |
| `getEntry` | ❌ | `PossiblyNegativeIndex`, `PossiblyTooLargeIndex` | **S** | `Palette.getEntry` non aveva specifica. In JML un metodo senza specifica ha un caso di default `requires true`, che con `also` si aggiunge al caso di `SimplePalette`, quindi il contratto complessivo ammetteva qualunque indice. |
| costruttore | ❌ | `ExceptionList` su `signals_only NullPointerException` | **L** | La specifica OpenJML di `Objects.requireNonNull(obj, msg)` dice che con `null` lancia, ma non quale eccezione (nel file c'è un `TODO`). |

**Fix dopo il run 1:**
- `Palette` (interfaccia): aggiunto `getEntry` con `public normal_behavior requires 0 <= index && index < length(); pure`, e `length` con `ensures \result >= 0; pure`. Il contratto ora sta nel supertipo e l'implementazione lo può solo indebolire.
- Costruttore: nessun fix (L). Che l'eccezione sia una NPE va mostrato con RAC.

**Run 2 (`esc-SimplePalette-v2.log`)**: **Valid 8, Invalid 1**, 2 failure (prima erano 4), 5,2 s. Il risultato coincide con l'atteso: `getEntry` diventa valido e resta solo l'`ExceptionList` del costruttore (L). È lo stato finale, non serve un run 3.

## Allocator, run 1 (`esc-Allocator.log`)
Riepilogo: **Valid 17, Invalid 8**, 25 metodi in totale (includono le classi usate, verificate insieme), 43 verification failures, 8 warnings, 38,6 s.
- Validi tra quelli specificati: `byteArray(int)`, `byteArray(long)`, `intArray`, `checkByteArray`. ESC li dimostra usando solo il *contratto* di `check(...)`, anche se `check(...)` stesso non è dimostrato: è la verifica modulare.
- Invalidi: `check(int)`, `check(int,int)`, `check(long,int)` e i non specificati `charArray`, `doubleArray`, `floatArray`, `longArray`, `shortArray`.

| Avviso | Metodi | Classe | Analisi |
|---|---|---|---|
| `PossiblyNegativeSize` (5) | `charArray`, `doubleArray`, `floatArray`, `longArray`, `shortArray` | **B** | `check()` restituisce le richieste negative senza rifiutarle, e `new T[-1]` lancia `NegativeArraySizeException`, un'eccezione non documentata nella Javadoc (`@throws` cita solo `AllocationRequestException`). **Conferma l'ipotesi.** Nei metodi specificati la precondizione `0 <= request` rende esplicito il requisito. |
| warning `assignable \everything` + `Assignable` (11) + `ExceptionList` (3) | `check(int)`, `check(int,int)`, `check(long,int)` | **S** (specifica mancante) | I costruttori di `AllocationRequestException` non avevano specifica, quindi per default potevano modificare tutto e lanciare qualunque eccezione. Questo rompe il `pure` e il `signals_only AllocationRequestException` dei tre `check`. |
| `Postcondition` (3) + `ExceptionalPostcondition` (2) | `check(int,int)`, `check(long,int)` | **L** | `Math.multiplyExact` e `Math.toIntExact` non hanno specifica in `specs/java/lang/Math.jml`, quindi il prover non conosce né il risultato né quando lanciano `ArithmeticException`. |

**Fix dopo il run 1** (solo commenti JML, nessuna modifica al codice):
- `ImagingRuntimeException`: i 2 costruttori ora sono `public normal_behavior pure` (chiamano `RuntimeException(...)`, già `pure` nelle specifiche di OpenJML).
- `AllocationRequestException`:
  - campi `limit` e `request` resi `spec_public`;
  - i 4 costruttori sono `public normal_behavior pure`, con `ensures this.limit == limit` (e `this.request == request` dove il parametro è il `BigInteger`);
  - l'helper privato `format` è dichiarato `pure` (usa `String.format`, che è `pure` nelle specifiche di OpenJML).
- `Math.*Exact`: **opzione 3a scelta.** Niente `--specs-path` personalizzato, perché un `Math.jml` nostro sostituirebbe per intero quello di OpenJML. Si documenta come limite e il comportamento di `check(int,int)` / `check(long,int)` si verifica con RAC.
- Ulteriore limite già noto: anche `BigInteger.valueOf` non ha specifica in OpenJML. È usato nel percorso di overflow di `check(int,int)` e nei costruttori `(int, int)` / `(int, long, Throwable)` di `AllocationRequestException`, quindi lì potrebbero restare avvisi (L).
- Type-check dopo i fix: `openjml -check` pulito su `Palette`, `SimplePalette`, `ImagingRuntimeException`, `AllocationRequestException` e `Allocator`; `mvn compile` verde.

**Run 2 (`esc-Allocator-v2.log`)**: **Valid 18, Invalid 7**, 27 failure (prima erano 43), 0 warning (prima erano 8), 27,3 s.
- `check(int)` diventa valido, e spariscono il warning `assignable \everything` e gli avvisi dovuti ai costruttori.
- Restano i 5 `PossiblyNegativeSize` (B).
- Su `check(int,int)` e `check(long,int)` restano `Assignable`, `ExceptionList`, `Postcondition` ed `ExceptionalPostcondition`. Sono dovuti a `Math.*Exact` e `BigInteger.valueOf`, che non hanno specifica (L, come previsto).
- È lo stato finale, non serve un run 3.

## RationalNumber, run 1 (`esc-RationalNumber.log`)
Riepilogo: **Valid 7, Invalid 8, Timeout 1** (`valueOf`), 16 metodi, 34 failure, circa 20 minuti.

| Metodo | Avviso | Classe | Analisi |
|---|---|---|---|
| `intValue`, `longValue` | `PossiblyDivideByZero`, `overflow in long divide` | **S** | `Number.jml` dichiara questi metodi `helper`, quindi l'invariante `divisor != 0` (e i range) **non viene assunto**. |
| `doubleValue` | `Postcondition` | **S** | Stessa causa: con `divisor == 0` il risultato è NaN, e `NaN == NaN` è falso. |
| `intValue` | `ArithmeticCastRange` (codice e `ensures`) | **S** | Il troncamento a int degli unsigned > 2^31-1 è voluto (`Number.intValue` restituisce un'approssimazione), ma OpenJML in modalità *safe* lo segnala come overflow. |
| `negate` | `Precondition` del costruttore privato, `Postcondition` | **B** | **Conferma le ipotesi 1 e 2**: `-Integer.MIN_VALUE` esce dal range int; un unsigned con divisore ≥ 2^31 diventa signed con divisore fuori range. |
| `negate` | `ExceptionList` (riga 358) | da capire | Si ricontrolla nel run 2. |
| `factoryMethod` | `ArithmeticCastRange` sul cast `(int) n`, timeout | **B** + L | **Conferma l'ipotesi 3** (`MIN_VALUE, -1` → `n = 2^31`). |
| `gcd` | `TerminationDecreases`, timeout | **L** | `%` su long è aritmetica non lineare. |
| `valueOf` | timeout (300 s) | **L** | L'ipotesi su NaN si verifica con RAC. |
| `toString`, `Option.toString` | `Postcondition` di `Object.jml` | **L** | `Object.toString()` in OpenJML è `assignable \everything`. |

**Fix dopo il run 1** (solo commenti JML):
- **R1:** `doubleValue` ha `requires divisor != 0`; `intValue` e `longValue` hanno `requires divisor != 0 && Integer.MIN_VALUE <= numerator && numerator <= 0xFFFFFFFFL`.
- **R2:** `intValue` è dichiarato `code_java_math spec_java_math`, perché l'aritmetica Java con wrap-around è il comportamento voluto.

**Run 2 (`esc-RationalNumber-v2.log`)**: **Valid 8, Invalid 7, Timeout 1**, 24 failure (prima erano 34), circa 17 minuti. L'atteso si è avverato **solo in parte**:
- `doubleValue` diventa **valido**: R1 funziona.
- In `intValue` spariscono i 4 `ArithmeticCastRange`: R2 funziona.
- **Restano** `PossiblyDivideByZero` su `intValue` e `longValue`, più `overflow in long divide` su `longValue`. Causa (**L**, più precisamente **subtyping comportamentale**): con `also` il metodo deve rispettare *anche* il caso ereditato da `Number.jml`, che non ha precondizione (`requires true`) ed è `helper`. Nel caso ereditato `divisor == 0` resta quindi possibile, e una sottoclasse non può rafforzare la precondizione del supertipo. L'invariante sarebbe l'unico strumento giusto, ma `helper` lo disattiva. Per eliminarli servirebbe una specifica `Number.jml` personalizzata, scartata come per `Math.jml` (opzione 3a). `doubleValue` passa perché la divisione tra double per zero non lancia eccezioni e la `ensures` ereditata è informale.
- `factoryMethod`: oltre all'`ArithmeticCastRange` ora il prover trova anche un controesempio alla **`Postcondition`** "stesso valore" (riga 64), e prima del timeout ci arrivava. Rafforza il **B** dell'ipotesi 3.
- `negate`: invariato (B). L'`ExceptionList` alla riga 365 (prima 358) resta **senza causa accertata**. La specifica JDK del costruttore di `NumberFormatException` è `pure`, quindi il sospetto è la concatenazione di stringhe nel messaggio. Lo trattiamo come L e lo verifichiamo con RAC.
- Invariati `gcd` (timeout), `valueOf` (timeout) e `toString` (L).
- È lo stato finale, non serve un run 3.

## SafeOperations, run 1 (`esc-SafeOperations.log`)
Riepilogo: **Valid 1, Invalid 1**, 2,2 s.
- `add`: le `Postcondition` alle righe 40 (somma) e 44 (il caso `ArithmeticException`) non sono dimostrate. È un limite (**L**): OpenJML non sa ragionare su `Arrays.stream(...).reduce(0, Math::addExact)`, quindi non collega il risultato a `\sum`.
- I warning sui trigger SMT dei quantificatori sono solo informativi.
- Il solo fix possibile sarebbe riscrivere il codice come ciclo: non lo facciamo, la proprietà si verifica con RAC.
- **Run 2 (`esc-SafeOperations-v2.log`)**, dopo aver riscritto la specifica con `(long)` al posto di `(\bigint)` per renderla eseguibile da RAC: **Valid 1, Invalid 1**, ma **16 failure** (prima 4). I 12 nuovi sono `ArithmeticCastRange`: il prover tratta ogni `\sum` di `long` come un cast a `long` e non riesce a dimostrare che non va in overflow (servirebbe un ragionamento non lineare su `values.length`). Lezione: una specifica comoda per RAC può peggiorare ESC.
- **Run 3 (`esc-SafeOperations-v3.log`)**: il contratto è scritto due volte, `/*-RAC@ ... @*/` con `\bigint` (letto da ESC) e `/*+RAC@ ... @*/` con `long` (letto solo da RAC). Risultato identico al run 1: **Valid 1, Invalid 1, 4 failure**, le stesse 2 `Postcondition` (L). È lo stato finale.

## ImageAsset, run 1 (`esc-ImageAsset.log`)
Riepilogo: **Valid 15, Invalid 3**, 18 metodi, 47 failure, circa 17 minuti (quasi tutti in timeout).
- Validi: costruttore pubblico, getter e setter.
- `ImageAsset()`: `NullField` → **B** per scelta di design. **Conferma l'ipotesi** sul costruttore richiesto da JPA.
- `onCreate` e `onUpdate`: `NullField` su tutti i campi, `InvariantExit`, `Assignable`, `ExceptionalPostcondition` e timeout → **L**. In `specs/java/time/Instant.jml` la specifica di `Instant.now()` è commentata, quindi la chiamata vale come `assignable \everything` e può lanciare qualunque eccezione.
- Non serve un run 2.

## ImageService, run 1 (`esc-ImageService.log`)
Riepilogo: **Valid 19, Invalid 11, Timeout 1** (`upload`), **Error 1**, 33 metodi (includono `ImageAsset` e `ImageResponse`), circa 55 minuti.

| Avviso | Dove | Classe |
|---|---|---|
| `Precondition` su `new ImageResponse(...)`: `createdAt` non-null | `ImageResponse.from` | **S** |
| `Object.equals` "precondition conjunct is false", `UndefinedCalledMethodPrecondition` | `findById`, `update`, `getAsset` e i chiamanti | **S** (`.equals` su `UUID`, che non ha specifica) |
| `InvariantEntrance` / `InvariantExit` di `ImageAsset` | `getAsset`, `content`, `convertToPng` | **L** (`repository.findById` di Spring Data non ha specifica) |
| `PossiblyNullReturn` | `findAll` | **L** (`Stream.toList`) |
| `Postcondition` | `update` (trim), `convertToPng` (`writeImageToBytes`, `endsWith`) | **L** |
| `INTERNAL ERROR: finally stack is unexpectedly empty` | tutti i metodi | **L** (bug di OpenJML) |
| errore `unknown constant i` | model method `isNotBlank` | **L** (bug di OpenJML con `\exists` nel corpo di un model method) |
| timeout | `upload`, `content`, `convertToPng`, `update`, `getAsset` | **L** |

**Fix dopo il run 1** (strada b: applicati e **non** rieseguiti, perché il run dura circa un'ora; si verificano con RAC):
- **S1:** in `ImageResponse` i campi `createdAt` e `updatedAt` sono `/*@ nullable @*/`.
- **S2:** le clausole `.equals(id)` sono state tolte dalla specifica statica e spostate in clausole `//+RAC@ ensures ...`, attive solo con `-rac`.

# RAC: crash di OpenJML e workaround

La prima compilazione `-rac` è andata in crash su 4 classi su 7 (`SimplePalette`, `PixelDensity`, `ImageAsset` compilavano). Sono bug di OpenJML 21.0.29 in modalità RAC, non presenti in ESC; ognuno è stato isolato su una copia dei sorgenti e corretto con codice equivalente, commentato nel sorgente:

| Classe | Crash | Workaround |
|---|---|---|
| `RationalNumber` | `ClassCastException JCAssignOp -> JCBinary` su `n >>= 1` nel `while` di `factoryMethod`; poi `No method of with 1 parameters ... in type \bigint` nella conversione delle specifiche a `\bigint` | `n = n >> 1` (stesso bytecode); compilazione RAC con `--spec-math=safe` |
| `Allocator` | `MISMATCHED BLOCKS-CBX` sulla chiamata a `Integer.getInteger` (blocco `static`); `NPE origin is null` su `ArrayList::new`; `JmlNotImplementedException: \fresh` dentro una `&&` | `getInteger` spostato nell'helper privato `readLimit()` marcato `//@ skiprac`; lambda `n -> new ArrayList<>(n)`; `ensures \fresh(\result)` separata da `ensures \result.length == request` (RAC salta `\fresh`) |
| `SafeOperations` | `NPE origin is null` su `Math::addExact`; `AssertionError` su `\sum` di `\bigint` | lambda `(a, b) -> Math.addExact(a, b)`; contratto duplicato `-RAC`/`+RAC` (`\bigint` per ESC, `long` per RAC, esatto: somme parziali < 2^62) |
| `ImageService` | `NPE origin is null` su `ImageResponse::from` | lambda `asset -> ImageResponse.from(asset)` |

Possibile effetto collaterale: SonarCloud potrebbe segnalare le lambda come smell (S1612, "usa un method reference"); sono giustificate dal commento.

**Primo segnale RAC** (prova su `SafeOperations`): `add(MAX_VALUE, 1, -1)` lancia `ArithmeticException` come da contratto, ma RAC segnala `JML unexpected exception for the signals_only clause` perché la specifica JDK di `IntStream.reduce` (`IntStream.jml:23-26`) non prevede eccezioni → **L** (specifica JDK incompleta).

## RAC libreria: risultati (`workingNotes/rac/rac-library.log`, `rac-library-summary.txt`)

Driver `workingNotes/rac/LibraryRacDriver.java`, script `run-library-rac.sh`. **52 scenari, circa 5 s**: 34 senza violazioni, 18 con violazioni, 18 terminati con un'eccezione Java (attese, catturate dal driver). Ogni scenario dichiara l'esito atteso (`OK`, `CALLER` = precondizione violata apposta dal driver, `B`/`L` = verifica a runtime di un risultato ESC).

**Ipotesi B confermate a runtime**
- `RN-05` `negate()` di `MIN_VALUE` → risultato `2147483648/1` signed: precondizione del costruttore privato, invariante in uscita da costruttore e `negate` (**ipotesi 1**).
- `RN-06` `negate()` unsigned con divisore 2^31 → stesse violazioni (**ipotesi 2**).
- `RN-10` `factoryMethod(MIN_VALUE, -1)` → `ArithmeticCastRange` sul cast `(int) n` e `postcondition` "stesso valore": restituisce `-2147483648/1` invece di `2147483648/1` (**ipotesi 3**, la stessa vista da ESC).
- `RN-15` `valueOf(NaN)` → `new RationalNumber(1, 0)`: precondizione `divisor != 0`, poi 9 violazioni a cascata dell'invariante (in `Option.factory`, `Option(...)`, sul risultato). Restituisce `1/0` (**ipotesi 4**).
- `RN-16` `valueOf(1e-12)` → `approx + 1` va in overflow (rilevato perché il codice è instrumentato in aritmetica *safe*): il limite inferiore intermedio diventa `1/MIN_VALUE`, cioè negativo. Il risultato finale `1/2147483647` è comunque il più vicino rappresentabile, quindi l'effetto qui è mascherato: **B** (overflow silenzioso), senza danni visibili in questo input.
- `AL-11..15` `char/short/long/float/doubleArray(-1)` → `NegativeArraySizeException` non documentata, nessuna violazione JML perché i metodi non hanno specifica (**B** di ESC `PossiblyNegativeSize` confermato).

**Limiti L di ESC risolti a runtime (il codice rispetta la specifica)**
- `AL-05`, `AL-08`: `check(int,int)` / `check(long,int)` con overflow → `AllocationRequestException`, nessuna violazione. Gli avvisi ESC erano dovuti solo a `Math.multiplyExact`/`toIntExact` senza specifica.
- `RN-08`: `negate()` unsigned non riducibile → `NumberFormatException` permessa da `signals_only`, nessuna violazione: l'`ExceptionList` di ESC (riga 365) era un falso positivo.
- `SP-04`: `new SimplePalette(null)` lancia proprio `NullPointerException`: l'`ExceptionList` di ESC era dovuto alla specifica incompleta di `Objects.requireNonNull`.
- `SO-03..05`: la nostra specifica di `add` è rispettata (`ArithmeticException` nel caso di overflow). RAC però segnala `signals condition is false` + `unexpected exception for the signals_only clause` sulla **chiamata a `IntStream.reduce`**: in `$OPENJML_HOME/specs/java/util/stream/IntStream.jml:23-26` `reduce` è `normal_behavior`, quindi non può lanciare. **L** (specifica JDK incompleta), lo stesso tipo di limite visto in ESC.
- `SO-04` `add(MAX_VALUE, 1, -1)`: `ArithmeticException` anche se il totale sta in un int. Conferma la scelta di quantificare su **tutte le somme parziali** nella precondizione.

**Scoperte nuove di RAC (non viste da ESC)**
- `RN-11` `factoryMethod(2^40, 3)`: oltre alla precondizione (percorso lasciato volutamente senza specifica), RAC segnala `ArithmeticCastRange` sul cast `(int) n` e il metodo **restituisce `0/1`**. Il ciclo di troncamento si ferma quando `|d| <= 1` anche se `n` è ancora fuori dal range int, e il cast lo azzera. È un **B nuovo**, nel percorso che non avevamo specificato. È raggiungibile da `valueOf`, che chiama `factoryMethod` con somme di due int (fino a 2^32).
- `SP-04` `new SimplePalette(null)`: `invariant is false on leaving method SimplePalette(...)`. Per la semantica di JML gli invarianti valgono anche all'**uscita eccezionale** di un costruttore, ma qui il costruttore lancia prima di assegnare `palette`, che resta `null`. L'oggetto non è raggiungibile da nessuno, quindi non è un difetto del codice: è una **sottigliezza della semantica JML**. ESC non l'aveva vista perché non sapeva che `requireNonNull` lancia. Classificata **S** (specifica troppo forte per il caso eccezionale), da documentare e non correggere.
- `PD-08` `createFromPixelsPerMetre(NaN, 72)`: oltre alle violazioni attese (precondizione, invariante), fallisce la **postcondizione del getter** `\result == horizontalDensity`, perché `NaN == NaN` è falso. È la stessa trappola di NaN incontrata con ESC su `doubleValue`; qui è una conseguenza dello stato già invalido.

**Violazioni del chiamante (`CALLER`), tutte rilevate come previsto**: `RN-03` (divisore 0), `AL-09` (`byteArray(-1)`), `SP-05/06` (indice fuori range), `PD-05/06` (conversione di una densità senza unità: senza RAC il codice restituisce silenziosamente `Infinity` e `NaN`), `PD-07/08` (densità negativa o NaN: precondizioni della factory e del costruttore privato, invariante sul risultato). RAC indica sempre il punto di chiamata: è il contratto che sposta la colpa sul chiamante.

**Tutto OK (0 violazioni)**: `RN-01/02/04/07/09/12/13/14`, `AL-01..04/06/07/10`, `SO-01/02/06/07`, `SP-01..03`, `PD-01..04`. In particolare il loop invariant e il `decreases` di `getPaletteIndex` reggono a runtime, così come la copia difensiva (`SP-02`) e le 18 conversioni di `PixelDensity`.

## RAC backend: risultati

Driver `workingNotes/rac/BackendRacDriver.java`, script `run-backend-rac.sh` (con `LOG_SUFFIX=-v2` conserva i log del run precedente). Niente Spring né database: repository in memoria (proxy dinamico di `ImageAssetRepository` che chiama `onCreate`/`onUpdate` su `save`, come JPA), `MockMultipartFile`, storage temporaneo in `backend/target/jml-rac/`. Circa 5 s per run.

**Run 1 (`rac-backend.log`, `rac-backend-summary.txt`), 38 scenari.** Due problemi, uno del driver e uno della specifica:
- **Contaminazione tra scenari (errore del driver).** IS-11 (upload con titolo di 121 caratteri) ha lasciato nel repository una riga che viola l'invariante, e IS-22 ha portato a 121 caratteri il titolo dell'immagine condivisa. Di conseguenza IS-13, IS-23, IS-25 e IS-29 mostrano 11-35 violazioni a cascata che non sono loro: RAC segnala l'invariante rotto **a ogni accesso successivo** all'oggetto. Corretto isolando gli scenari `CALLER` (`sandboxed`: snapshot e ripristino del repository; IS-21/22 lavorano su un asset usa e getta). Il fenomeno è riprodotto apposta in IS-31.
- **S: `UpdateImageRequest.description` `non_null` per default.** IS-18/20/21 (`update` con descrizione `null`, che l'API ammette e che `update()` gestisce) violano la precondizione del costruttore del record, il campo non-null e il valore di ritorno di `description()`. ESC non l'aveva visto perché non verifica il chiamante (il controller). **Fix:** prima `/*@ nullable @*/` sul componente, che però **non ha effetto**: sesto bug di OpenJML 21.0.29, riprodotto su un record minimo (il modificatore `nullable` su un componente di record viene ignorato se lo stesso componente ha un'annotazione Java come `@Size`, in qualunque ordine; `ImageResponse` non ne soffre perché i suoi componenti `nullable` non hanno annotazioni). Fix definitivo: `/*@ nullable_by_default @*/` sul record e `request.title() != null` esplicito nella precondizione di `ImageService.update` (lo garantisce `@NotBlank`). `-check` pulito, test del backend verdi (29/29).
- Inoltre il conteggio dei summary ora include le righe `Runtime exception while evaluating ... undefined` (marcate `UNDEFINED`), che non contengono `verify:`.

**Run 2 (`rac-backend-v2.log`, `rac-backend-summary-v2.txt`), 39 scenari**: 27 senza violazioni, 12 con violazioni, 12 terminati con un'eccezione Java (attese).

*Ipotesi e risultati ESC verificati a runtime*
- **IA-02** `onCreate`/`onUpdate`: nessuna violazione. Gli avvisi ESC (`Instant.now()` senza specifica) erano solo **L**.
- **IA-06** costruttore `protected` richiesto da JPA: **B per scelta di design confermato**, ma con una lezione sui limiti di RAC. L'invariante `title.length() <= 120` con `title == null` lancia NPE durante la valutazione: RAC stampa `Runtime exception while evaluating postconditions - postconditions are undefined in JML` e **non segnala la violazione** (nel run 1, senza chiamare un getter, lo scenario risultava con 0 violazioni). Le violazioni `non-null field is null` emergono solo quando si legge un campo (nel run 2 il driver chiama `getTitle()`). ESC invece l'aveva trovato staticamente (`NullField`): **ESC e RAC sono complementari**.
- **IA-04, IS-11** titolo di 121 caratteri: **ipotesi confermata**. Né il costruttore di `ImageAsset` né `upload` controllano la lunghezza: il vincolo è garantito solo da `@Size` nel controller. RAC lo intercetta come violazione di precondizione del chiamante e poi dell'invariante sull'oggetto creato. **IS-31** mostra cosa succede se la riga arriva comunque nel repository: 85 violazioni, l'invariante rotto viene segnalato a ogni lettura (`findAll`, `ImageResponse.from`, i getter).
- **IS-10** titolo `"   "`: precondizione `isNotBlank` violata, e il servizio salva un titolo vuoto (anche qui il vincolo è solo nel controller, `@NotBlank`). I model method `isNotBlank`/`isTrimmed`, che in ESC davano un errore interno (`unknown constant i`), in RAC funzionano.
- **IS-16** entità mai salvata (timestamp `null`): 0 violazioni, il **fix S1** dopo ESC (`ImageResponse` con timestamp `nullable`) funziona.
- **IS-17** repository difettoso che restituisce un'altra riga: 3 violazioni di postcondizione, esattamente le clausole **solo-RAC** `//+RAC@ ensures \result.getId().equals(id)` (`getAsset`, riga 223) e `\result.id().equals(id)` (`findById`, riga 85). Il **fix S2** (spostare `UUID.equals` in clausole solo-RAC) è l'unico modo di verificare questa proprietà.
- **IS-12** errore del database su `save`: l'eccezione viene propagata e il file salvato viene eliminato (file su disco 4 prima, 4 dopo): `deleteQuietly` funziona.
- **IS-27** `convertToPng` con il file mancante: il servizio risponde correttamente 500, ma RAC segnala `unexpected exception for the signals_only clause: java.nio.file.NoSuchFileException` sulla chiamata a `Files.readAllBytes`. In `$OPENJML_HOME/specs/java/nio/file/Files.jml:169-172` il metodo ha solo un caso `normal_behavior`, quindi non può lanciare: **L**, specifica JDK incompleta (come `IntStream.reduce` nella libreria).
- **IS-03** percorso non valido (`"bad\0path"`): `InvalidPathException` ammessa da `signals_only`, ma RAC segnala l'invariante `storageDir != null` falso all'**uscita eccezionale del costruttore**. È la stessa sottigliezza della semantica JML vista in `SimplePalette(null)` (SP-04): **S**, da documentare.
- **IS-28** ipotesi `AllocationRequestException` non catturata in `convertToPng`: **non confermata attraverso l'API**. Un PNG con il solo header da 20000×20000 viene rifiutato prima di allocare (`PNG missing image data` → 422). Per arrivare al limite di `Allocator` (1 GB, cioè più di 268M pixel in `int[]`) servirebbe un'immagine molto oltre `MAX_PIXELS` (40M pixel), che `upload` rifiuta già. È `MAX_PIXELS` a proteggere il servizio. *Nota a margine, fuori da RAC:* in un esperimento con la libreria non instrumentata e heap di 512 MB, lo stesso PNG con un `IDAT` vuoto (17000² e 20000²) ha prodotto un `OutOfMemoryError` prima del controllo di `Allocator`. Non è raggiungibile dall'API: solo se il file su disco viene sostituito.
- **Ipotesi non verificabile:** `deleteQuietly` con `SecurityException`. Sul JDK 21 il SecurityManager non si può più attivare.

*Violazioni del chiamante (`CALLER`), tutte rilevate*: IA-03 (`onUpdate` prima di `onCreate`), IA-04/05/07 (titolo lungo, larghezza 0, `setTitle` lungo), IA-08 (`setDescription(null)`), IS-02 (repository `null`), IS-10/11/21/22 (titolo vuoto o lungo in `upload` e `update`).

*Tutto OK (0 violazioni)*: IA-01/02, IS-01, IS-04..09 (upload valido con trim, nome file troncato a 255, file vuoto, formato sconosciuto, metadati illeggibili, immagine oltre `MAX_PIXELS`), IS-12..16, IS-18..20, IS-23..26, IS-28..30.

## Da eseguire
- [x] `reports/verification.md` riscritto con tutte le sezioni richieste (4.966 caratteri).
- [x] Log RAC finali copiati in `reports/exports/jml-logs/` (`rac-*.log`, `rac-*-summary*.txt`). Driver e script restano in `workingNotes/rac/` e sono linkati dal report.
- [ ] Commit.
