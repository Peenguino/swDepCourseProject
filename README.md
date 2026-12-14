# Software Dependability Project

[![CI Pipeline](https://github.com/Peenguino/swDepCourseProject/actions/workflows/ci.yml/badge.svg)](https://github.com/Peenguino/swDepCourseProject/actions/workflows/ci.yml)
[![Codecov](https://codecov.io/gh/Peenguino/swDepCourseProject/branch/master/graph/badge.svg)](https://codecov.io/gh/Peenguino/swDepCourseProject)
[![JaCoCo line (library)](https://img.shields.io/badge/JaCoCo%20line%20(library)-93.5%25-brightgreen)](./reports/coverage.md)
[![JaCoCo line (backend)](https://img.shields.io/badge/JaCoCo%20line%20(backend)-97.2%25-brightgreen)](./reports/coverage.md)
[![Mutation (library)](https://img.shields.io/badge/PITest%20mutation%20(library)-88%25-brightgreen)](./reports/mutation.md)
[![Mutation (backend)](https://img.shields.io/badge/PITest%20mutation%20(backend)-100%25-brightgreen)](./reports/mutation.md)

## List of reports

- [Lab 1 - Continuous Integration & Continuous Delivery](./reports/CICD.md)
- [Lab 2 - Containerization](./reports/Docker.md)
- [Lab 3 - Writing Test Cases with JUnit and Mockito](./reports/testing.md)
- Lab 4 - Code Coverage and Mutation Testing with JaCoCo and PiTest
    - [Report 1 - Code Coverage (JaCoCo)](./reports/coverage.md)
    - [Report 2 - Mutation Testing (PiTest)](./reports/mutation.md)
- [Lab 5 - Formal Verification with JML and OpenJML](./reports/verification.md)
- [Lab 6 - Microbenchmarking with JMH](./reports/benchmarking.md)
- [Lab 7 - Code Security Analysis Integrated in GitHub](./reports/security.md)
- [Lab 8 - Security and Code Quality with GitGuardian, Snyk and SonarQube Cloud](./reports/Security_and_Quality.md)

## Commons Imaging Gallery - Demo

Demo composed by
- Frontend service Vanilla JS.
- Backend service Spring Boot.
- DB service PostgreSQL.

```bash
cp .env.example .env

# Define the password in .env, and then run:
docker compose up --build -d
```

Open `http://localhost:8080`.

To stop each container and the full application `docker compose down`.

The images and their entries will be handled through volume usage in `db_data` e `image_data`.