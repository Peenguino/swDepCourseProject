# Lab 8 - Security and Code Quality

We added GitGuardian, Snyk and SonarQube Cloud to the pipeline, saved a **baseline** of their results, worked on the findings and saved a second version (**v2**).

| | Baseline (`3a4fe130`) | v2 (`d7930d4c`) | Exports |
|---|---|---|---|
| **CI run** | Failed (Snyk) | **Passed** | [baseline](../workingNotes/lab8-baseline/ci-run.json), [v2](../workingNotes/lab8-v2/ci-run.json) |
| **GitGuardian**, open incidents | 1 | **0** | [baseline](../workingNotes/lab8-baseline/gitguardian.json), [v2](../workingNotes/lab8-v2/gitguardian.json) |
| **Snyk**, critical / high | 22 / 54 | **0 / 0** (1 ignored) | [baseline](../workingNotes/lab8-baseline/snyk.json), [v2](../workingNotes/lab8-v2/snyk-step3-policy-ignore.json) |
| **SonarQube**, open issues | 72 | **0** (19 fixed, 53 accepted) | [baseline](../workingNotes/lab8-baseline/sonarcloud.json), [v2](../workingNotes/lab8-v2/sonarcloud.json) |

## Tool Integration

The tools run in [`ci.yml`](../.github/workflows/ci.yml) after the `test` job:

| Tool | Job | What it does | Blocks CI |
|---|---|---|---|
| **GitGuardian** | `security` | Scans every pushed commit for secrets | Yes |
| **Snyk** | `security` | `monitor` updates the dashboard, `test` fails from **high** severity | Yes |
| **SonarQube Cloud** | `quality` | Analyzes the code, reusing the JaCoCo reports of `test` | No |

- **Tokens** are stored only as GitHub secrets, third-party actions are pinned to a commit SHA.
- **Snyk** runs as CLI and not as Maven action, because the backend needs the library SNAPSHOT built in the same job.

## Security Findings

### Secrets (GitGuardian)

2 incidents, **no real secret**, both closed as false positives:
- An error message in `docker-compose.yml`, seen as a password. The real one is in the git-ignored `.env`.
- Our own notes about the first incident, which **blocked the CI**. We reworded them.

### Vulnerabilities (Snyk)

All of them were in the **backend** dependencies, none in the library.

| Step | Critical | High | Total | Export |
|---|---|---|---|---|
| Baseline, Spring Boot 3.5.7 | 22 | 54 | **76** | [json](../workingNotes/lab8-baseline/snyk.json) |
| 1. Spring Boot 3.5.16 | 14 | 31 | **45** | [json](../workingNotes/lab8-v2/snyk-step1-boot-3.5.16.json) |
| 2. Spring Boot 4.2.0 | 0 | 1 | **1** | [json](../workingNotes/lab8-v2/snyk-step2-boot-4.2.0.json) |
| 3. Ignore rule | 0 | 0 | **0** | [json](../workingNotes/lab8-v2/snyk-step3-policy-ignore.json) |

- **Step 1**: patch update. We also forced `commons-lang3` 3.22.0, because Spring Boot replaced it with a vulnerable version.
- **Step 2**: 16 vulnerabilities (4 critical) had a fix only in Spring Boot 4, so we did the major update.
- **Step 3**: `jaxb-core` 4.0.10 already contains the fix (we compared the sources), but Snyk still reports it. It is ignored in [`.snyk`](../backend/.snyk) with a reason and an **expiry date** (2027-01-11).

**Check after the update**: all backend tests pass and the Docker Compose stack is healthy with PostgreSQL.

## Code Quality Metrics

| SonarQube metric | Baseline | v2 |
|---|---|---|
| Reliability | E | **A** |
| Security / Maintainability | A / A | A / A |
| Blocker / Critical / Major issues | 7 / 50 / 15 | **0 / 0 / 0** |
| Coverage | 90.7% | 90.7% |
| Duplicated lines | 2.4% | 2.4% |
| Technical debt | 50 min | 0 min |

**Fixed in the code (19)**:
- **2 real bugs** on truncated images: RGBE accepted the file with wrong pixels, XPM crashed with a `NullPointerException`. Now both throw `ImagingException`, with new tests that failed before the fix.
- **11 comparators** used a subtraction that can overflow, replaced with `Integer.compare`.
- **6 other fixes**, such as a stream not always closed and a duplicated field.

**Accepted with a comment (53)**, because a fix would break the public API of the library:
- **49 critical** (`S2390`): a single design choice in `AbstractFieldType`, reported 49 times.
- **4 blocker** (`S1845`): public enum field called `name`.

Rating A is **not only due to fixes**: without the accepted issues Reliability would be D. The remaining risk is a theoretical deadlock during class loading (`S2390`).

## Conclusions

- **Secret scanning** must run on every push: a secret in a public repository is already compromised, even if deleted later.
- **Vulnerabilities come from dependencies too**: all 76 were in imported libraries, not in our code. 
    - The Dependabot check passed on the same commit, so one tool is not enough.
- **High coverage does not mean no bugs**: with 90.7% coverage, SonarQube still found two.
- **Results must be reviewed**: we found false positives and an outdated vulnerability database.
- **Exceptions need a reason** and, if possible, an expiry date.
