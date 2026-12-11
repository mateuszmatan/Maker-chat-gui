# Testing Guide

| | |
|---|---|
| **Document** | Testing guide |
| **Application** | `maker-chat-gui` (AIden) |
| **Applies to** | Version 1.0.0 |
| **Last updated** | 11 December 2026 |

## 1. Scope

This guide describes the automated tests of AIden: what each level of testing covers, how to run it and which quality requirements the build enforces. The backend tests are written in Groovy with the Spock framework and are located in `backend/src/test/groovy`. The frontend tests are written with Jasmine and are located next to the code they test, in `frontend/src`.

## 2. Backend test levels

| Level | Specifications | Tests | What it establishes |
|---|---|---|---|
| Unit | `config`, `controller`, `mapper`, `repository`, `service`, `utils`, `validator` | 278 | The behaviour of one class with its collaborators replaced by Spock mocks: the chat flow with every outcome, the classification of AI Lab failures, the client of the data services, the SQL checks, export, feedback, permissions, prompt versions, user administration, event list, metrics and the model of the communication path. Repository specifications run against H2. |
| Smoke | `smoke/ApplicationSmokeSpec` | 13 | The assembled application answers over HTTP: a question from the request to the result table, history, export, feedback, the GPM list and the path of an event, a new prompt version that is used by the next question, disabling a user, metrics, the access rules, the OpenAPI document and the page routes |
| Regression | `regression/ApiContractRegressionSpec` | 14 | The contract other components depend on: the names of all JSON fields of the API, the form of dates and status values, the request sent to AI Lab, the request sent to a data service, the problem documents |
| Regression | `regression/ChatFlowRegressionSpec` | 18 | Every way a request can end, with the message to the user, the calls that were and were not made, the status of every stage and step, and times that add up to the total time of the event |
| Regression | `regression/AdministrationRegressionSpec` | 21 | The rules of the Admin panel and of the GPM view: exactly one active prompt version, version numbering, protection of the active version and of every version that a request has used, normalisation of users and permissions, disabling and enabling, the filters, sorting and paging of the event list, the period of the metrics |
| Regression | `regression/PromptVersionInUseRegressionSpec` | 1 | A prompt version is protected from the moment its first request is sent: a change is refused while that request is still waiting for the answer of AI Lab |
| Performance | `performance/ApplicationPerformanceSpec` | 7 | The application's own overhead stays within fixed limits, see section 6 |

### 2.1 The test environment

The specifications of the smoke, regression and performance levels start the real application: its controllers, access rules, services, repositories and JSON mapping, with an H2 database in place of Oracle. They are built from three classes in the package `support`.

| Class | Role |
|---|---|
| `ApplicationSlice` | The Spring configuration of the tests. It lists the controllers, services and configuration classes of the application explicitly. Replaced are only the accessor of the BBH single sign-on, so that a specification can choose the signed-in user, the BBH monitoring logger, and the TLS set-up of the AI Lab client, which needs the BBH trust store. |
| `ApplicationSpecification` | Base class with the reference data (domains, a prompt version, a role mapping), sign-in helpers for a business user, a production manager and an administrator, and helpers that send requests and read JSON |
| `ExternalServices` | AI Lab and a data service as real HTTP servers inside the test process. The application reaches them through its production HTTP clients, so serialisation, headers, status handling and time-outs are part of what is tested. |

`ExternalServices` answers by key words in the question:

| Question contains | Behaviour |
|---|---|
| `outage` | AI Lab answers HTTP 503 |
| `delete` | The model rejects the question as a data modification |
| `weather` | The model rejects the question as out of scope |
| `desk` | The data service answers HTTP 500 with a database error |
| `period` | The model returns SQL with an unresolved placeholder |
| `every trade` | The data service returns a large table |
| anything else | A small result table |

The stand-in records every call it receives, so a specification can assert what was sent and what was never sent. Delays can be set per service to make the measured times predictable, and the answer of AI Lab can be held back to examine the application while a request is in progress.

A controller, service or configuration class that is added to the application must also be added to `ApplicationSlice`. Otherwise it does not take part in these levels, and a specification that needs it fails at start-up.

### 2.2 Outside the scope of the automated tests

- The behaviour of the native queries of the event list on Oracle. The tests run them on H2.
- The real AI Lab, the real data services and the BBH single sign-on.
- The correctness of generated SQL against real data.

These points are verified after a deployment, see the [installation and deployment guide](SETUP.md), section 7.4.

## 3. Frontend tests

The frontend has 31 specifications with 191 tests. They run in headless Chrome with Karma.

| Area | What it establishes |
|---|---|
| Page frame and routes | The tabs shown for each combination of permissions, the notice for a disabled user, the route guards |
| Chat | Sending a question, showing tables, messages and SQL, the domain picker, the history of conversations, feedback, export |
| GPM | Filters, sorting, paging, the dialog of an event with the stage pipeline, the communication path with its times and the details shown for a stage or a step |
| Admin | Prompt versions, users and roles, metrics |
| Services, pipes and helpers | The requests sent to the API, the formatting of dates and durations |

HTTP calls are replaced by the testing module of Angular; no application server is needed.

## 4. Running the tests

### 4.1 Backend

Inside the BBH network:

```bash
./gradlew clean check                                 # all levels and the coverage requirement
./gradlew :backend:test --tests '*SmokeSpec'          # one level only
./gradlew :backend:test --tests '*RegressionSpec'
./gradlew :backend:test --tests '*PerformanceSpec'
```

Outside the BBH network, add `-PoutsideBbh` to each command, for example `gradle -PoutsideBbh clean check`.

### 4.2 Frontend

```bash
CHROME_BIN=<path-to-chrome> ./gradlew :frontend:testAngular
```

Outside the BBH network, add `-PoutsideBbh`. The task is skipped when `CHROME_BIN` is not set. In the directory `frontend`, the same tests run with `npm test`, or with `npm run test:local` outside the BBH network.

### 4.3 Reports

| Report | Location |
|---|---|
| Backend test results | `backend/build/reports/tests/test/index.html` |
| Backend coverage | `backend/build/reports/jacoco/test/html/index.html` |
| Backend coverage, machine-readable | `backend/build/reports/jacoco/test/jacocoTestReport.xml` |
| Frontend coverage | `frontend/coverage/index.html` |
| Frontend coverage, machine-readable | `frontend/coverage/lcov.info` |

### 4.4 Pipelines

| Pipeline | Tests it runs |
|---|---|
| DevSecOps pipeline (`Jenkinsfile`, `config.yaml`) | `:frontend:testAngular` and `test`, which runs the backend specifications of all levels. The pipeline requires 60% line coverage from the JaCoCo report. A smoke test job is configured as a separate, required job. |
| `Jenkinsfile-artifact` | `:backend:test` and `:frontend:testAngular` |

## 5. Coverage requirement

### 5.1 Backend

The build measures coverage with JaCoCo. The task `check` fails when fewer than 60% of the instructions of the production code are covered. Code generated by Lombok is excluded from the measurement. In a build with `-PoutsideBbh` the stand-ins for BBH libraries are excluded as well.

| Measure | Required | Measured on 11 December 2026 |
|---|---|---|
| Instructions | 60% by `check` | 92.2% |
| Lines | 60% by the DevSecOps pipeline | 90.0% |
| Branches | not enforced | 84.9% |

The measured values come from a build with `-PoutsideBbh` and 352 tests.

### 5.2 Frontend

Karma fails the test run when the coverage of statements, branches, functions or lines falls below 80%.

| Measure | Required | Measured on 11 December 2026 |
|---|---|---|
| Statements | 80% | 98.1% |
| Branches | 80% | 89.8% |
| Functions | 80% | 99.3% |
| Lines | 80% | 98.7% |

The measured values come from a build with the v6 stand-ins. The stand-ins themselves are excluded from the measurement.

## 6. Performance limits

The performance specification measures the work of the application server itself: the access rules, the chat flow with its audit records, the queries of the event list and of the metrics, and the JSON mapping. AI Lab and the data service are the stand-ins of section 2.1 and the database is H2, so the figures say nothing about the duration of real requests.

The limits are set far above the measured values on purpose. A failure indicates a real regression and not a busy build machine.

| Scenario | Limit | Measured on 11 December 2026 |
|---|---|---|
| A page of the event list from an audit log of 20,000 events | 95th percentile below 1 s | About 50 ms |
| A filtered and sorted page of the event list | 95th percentile below 2 s | About 30 ms |
| Metrics of 30 days over 20,000 events | 95th percentile below 5 s | About 100 ms |
| The prompt versions of a domain with their use, from an audit log of 20,000 events | 95th percentile below 1 s | About 20 ms |
| An answer of 5,000 rows, cut to the first 50 rows for the chat and for the event details | Question below 10 s; event details 95th percentile below 2 s | Question about 0.2 s; details about 20 ms |
| 200 consecutive questions through the whole chat flow | 95th percentile below 1 s | About 30 ms |
| 40 users asking five questions each at the same time, with 50 ms in AI Lab and 20 ms in the data service | All 200 questions answered and recorded with their timings, 95th percentile below 5 s, total below 30 s | 95th percentile about 0.3 s, total about 1.2 s |

The measured values are printed to the output of the specification and appear in the test report.

## 7. Conventions for new tests

- Write backend specifications in Spock, with one behaviour per feature method and a name that states the expected behaviour.
- Use `where:` tables for variations of the same behaviour.
- Test a rule in a unit specification of the service that owns it, with Spock mocks for its collaborators.
- Add a case to `ApiContractRegressionSpec` whenever a change affects a JSON field, a status value or a request to AI Lab or to a data service.
- Add a case to `ChatFlowRegressionSpec` for every new way a request can end.
- Extend `ApplicationSmokeSpec` when a new function becomes available over HTTP.
- Keep performance limits far above the measured values, and state the measured value in this guide.
- Write a Jasmine specification next to every new component, service and pipe of the frontend.
- Do not use real client names, account numbers, LAN IDs or credentials in test data.
- Do not disable a failing test. Correct the code or the test.
