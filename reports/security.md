# Lab 7 - Security Strategy

## 1. Code Scanning Configuration

CodeQL runs in **advanced setup** through [`codeql-analysis.yml`](../.github/workflows/codeql-analysis.yml) on every push and pull request to `master`:
- **Languages**: `java` (library and backend) and `actions` (workflow files).
- **Query suite**: `security-and-quality`.
- **Build**: JDK 21, `mvn install -DskipTests` on the library, then `mvn compile` on the [backend](../backend/pom.xml), so both modules are analyzed.
- **Action**: `codeql-action@v4`; the stale **Default setup** configurations were deleted.

## 2. Secret Scanning Setup

Secret scanning and **push protection** (which blocks pushes containing a recognised secret) are enabled with no custom patterns. All secrets live outside the code: 
- Docker Hub credentials in the `DOCKER` environment
- `DEPENDABOT_TOKEN` as a repository secret
- Database password in a git-ignored `.env` (only [`.env.example`](../.env.example) is committed).

## 3. Dependabot Configuration

[`dependabot.yml`](../.github/dependabot.yml) configures two ecosystems:
- `maven`, checked **weekly**, with at most 10 open PRs.
- `github-actions`, checked **quarterly**. Dependabot also updates actions that are pinned to a SHA.

### Benchmark environment: accepted risk and exclusion

All 13 Dependabot alerts were raised on [`requirements-cpu.txt`](../workingNotes/benchmarking/S3/requirements-cpu.txt) (`torch 2.0.1+cpu`, `scikit-learn 1.2.2`). It is **not application code**: it pins the Python 3.9 environment of the **AMBER/JPT** service, which we used only during the S3 JMH benchmarks (see [Lab 6](./benchmarking.md)).

It runs only locally (`localhost:5001`) and is not part of the backend or the Docker image, so it never reaches production.

The versions are pinned **on purpose**: benchmark results are only comparable if the environment can be rebuilt exactly.

Merging the PRs would make the environment unrebuildable, and upgrading everything would change the benchmark baseline, so we accepted the risk: we closed the PRs without merging and dismissed all 13 alerts as *"Vulnerable code is not actually used"*.

As the choice is deliberate, we stopped checking that code with a **repository auto-triage rule** (*Settings → Advanced Security → Dependabot rules*): it automatically dismisses current and future alerts whose manifest path is `workingNotes/benchmarking/S3/requirements-cpu.txt`.

<div style="text-align: center;">
    <img src="img/acceptedAlertsBenchmarkEnv.png" width="500">
</div>

## 4. Security Integration

The [CI pipeline](../.github/workflows/ci.yml) has a `security` job that starts after `test` (`needs: test`):
1. A CodeQL Java analysis.
2. On `push`, a call to the Dependabot alerts API (`?state=open`).
    - Any open alert outside `workingNotes/benchmarking/` fails the job.

**Quality gate**: a failing `security` job fails the CI, so [`docker-build.yml`](../.github/workflows/docker-build.yml) (runs only after a green CI) does not publish the image.

**Token**: `GITHUB_TOKEN` cannot read Dependabot alerts (`security-events` covers only code scanning), so the step uses a **fine-grained PAT**: read-only, this repository only, with expiry. It runs only on `push`: fork and Dependabot PRs get no secrets.

## 5. Security Policy

- **Prioritization** by severity and exposure.
- **Remediation**: fix with a regression test where possible, dismissing only with a written reason.
- **Dependabot PRs**: merged only after changelog review and a green CI, closed with a reason if they break a pinned environment.
- **Secrets**: GitHub secrets only, least privilege.
- **Extra**: `permissions: contents: read` in workflows and third-party actions pinned to commit SHAs.

## 6. Security Metrics

**Code scanning**: 138 alerts in total.

| Type | Alerts | Outcome |
|---|---|---|
| Security High | 4 | 1 fixed ([`TiffReader`](../src/main/java/org/apache/commons/imaging/formats/tiff/TiffReader.java) `int` loop counter). 2 false positives (`RationalNumber`). 1 in tests (`ImageAsserts`) |
| Security Medium | 7 | All fixed: 2 workflows without `permissions`, 5 unpinned third-party actions |
| Quality Error | 3 | 1 fixed ([`ImageBuilder.setRgb`](../src/main/java/org/apache/commons/imaging/common/ImageBuilder.java) off-by-one, with test). 2 dismissed (`PackBits`, `IptcParser`: worst case an exception) |
| Quality Warning | 23 | Dismissed: upstream code |
| Quality Note | 101 | 2 fixed (unused parameters in [`ApiExceptionHandler`](../backend/src/main/java/it/course/imaging/image/ApiExceptionHandler.java)). 99 dismissed: upstream code |

**Secret scanning**: 0 alerts.

**Dependabot**: 13 alerts (benchmark environment, see section 3): 1 Critical, 3 High, 4 Moderate, 5 Low.

**Time to remediate**: about 1 day (opened 2026-12-03, fixed or dismissed 2026-12-04); for the benchmark environment this was a risk-acceptance decision.
