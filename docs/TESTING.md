# Testing Guide

| | |
|---|---|
| **Document** | Testing guide |
| **Application** | `maker-chat-gui` (AIden) |
| **Applies to** | Version 1.0.0 |
| **Last updated** | 17 December 2026 |

## 1. Scope

This guide describes the automated tests of AIden: what each level of testing covers, how to run it and which quality requirements the build enforces. The backend tests are written in Groovy with the Spock framework and are located in `backend/src/test/groovy`. The frontend tests are written with Jasmine and are located next to the code they test, in `frontend/src`.

## 2. Backend test levels

| Level | Specifications | Tests | What it establishes |
|---|---|---|---|
| Unit | `config`, `controller`, `entity`, `mapper`, `repository`, `service`, `utils`, `validator` | 428 | The behaviour of one class with its collaborators replaced by Spock mocks: the chat flow with every outcome and the order in which several services of a domain are asked, the classification of AI Lab failures, the clients of the data services and of IDF, the registry of backend services with the rules for names, ports and addresses, the administration of the domains with the conditions for a deletion, the domains offered in the chat, the messages for a service that does not respond, the status check of the services, the loading of the dictionary of sensitive terms in the background, the SQL checks, export, feedback, permissions, prompt versions, event list, metrics and the model of the communication path. Repository specifications run against H2. `config/db/EmbeddedAuditDatabaseSpec` builds the embedded database of the profile `local` with the Liquibase changelog and reads its sample data through the repositories and the event list. `config/db/LiquibaseChangelogSpec` generates the statements of the changelog for Oracle without a database and checks that only the registry table and the new columns are created there, applies the changelog twice to an empty H2 database, and applies the change set that disables the domains the chat did not offer to a table with existing domains; an external database receives neither the changelog nor the sample data while Liquibase is switched off. |
| Smoke | `smoke/ApplicationSmokeSpec` | 17 | The assembled application answers over HTTP: a question from the request to the result table, history, export, feedback, the GPM list and the path of an event, a new prompt version that is used by the next question, metrics, the status of the services, a domain that is added, disabled and deleted, the access rules, the log level of the session validation, the OpenAPI document with the complete list of the Admin panel paths, and the page routes |
| Regression | `regression/ApiContractRegressionSpec` | 17 | The contract other components depend on: the names of all JSON fields of the API, the form of dates and status values, the request sent to AI Lab, the request sent to a data service, the problem documents |
| Regression | `regression/ChatFlowRegressionSpec` | 11 | Every way a request can end, with the message to the user, the calls that were and were not made, the status of every stage and step, and times that add up to the total time of the event; the profile a user receives at the first sign-on |
| Regression | `regression/AdministrationRegressionSpec` | 23 | The rules of the Admin panel and of the GPM view: exactly one active prompt version, version numbering, protection of the active version and of every version that a request has used, access to the Admin panel and to the GPM view by the permissions of the session alone, the filters, sorting and paging of the event list, the period of the metrics |
| Regression | `regression/BackendServiceRegistryRegressionSpec` | 17 | Registration of backend services in the running application: the list with domains and called addresses, an added service that takes over when the first service of its domain does not respond, the reason of every service in the answer and in the GPM view, a changed address and port, a removed service, a domain without services, the name of the answering service kept with the event, the refusal of invalid entries with 400, 404 or 409, and the access rules |
| Regression | `regression/DomainAdministrationRegressionSpec` | 15 | Administration of the domains in the running application: the list with the state, the prompt versions, the prompts of users, the last prompt and the services of every domain; an added domain that the chat offers and that answers once a service is registered; a disabled domain that the chat no longer offers and that refuses a question with a message shown in the GPM view, and that is offered again when enabled; a changed name; the deletion of a domain together with its services; the refusal to delete a domain with prompt versions or with prompts from users; the refusal of invalid entries with 400, 404 or 409; and the access rules |
| Regression | `regression/PromptVersionInUseRegressionSpec` | 1 | A prompt version is protected from the moment its first request is sent: a change is refused while that request is still waiting for the answer of AI Lab |
| Regression | `regression/ServiceAvailabilityRegressionSpec` | 10 | The status of the services while they respond, when one stops responding and when it recovers, with the time of the last response; the message a user receives when AI Lab, the data service or IDF does not respond, and the same message in the event list and in the event details of the GPM view; every view is served while no service responds |
| Regression | `regression/StartWithoutServicesRegressionSpec` | 1 | The application starts while none of the services answers, serves its views and reports every missing service in the status |
| Performance | `performance/ApplicationPerformanceSpec` | 7 | The application's own overhead stays within fixed limits, see section 6 |

### 2.1 The test environment

The specifications of the smoke, regression and performance levels start the real application: its controllers, access rules, services, repositories and JSON mapping, with an H2 database in place of Oracle. They are built from three classes in the package `support`.

| Class | Role |
|---|---|
| `ApplicationSlice` | The Spring configuration of the tests. It lists the controllers, services and configuration classes of the application explicitly. Replaced are only the accessor of the BBH single sign-on, so that a specification can choose the signed-in user, the BBH monitoring logger, and the TLS set-up of the AI Lab client, which needs the BBH trust store. |
| `ApplicationSpecification` | Base class with the reference data (domains, a prompt version, a role mapping), sign-in helpers for a business user, a production manager and an administrator, and helpers that send requests and read JSON |
| `ExternalServices` | AI Lab, a data service, a standby data service and IDF as a real HTTP server inside the test process, with a health address for the status check. The data service and IDF are registered in the service registry when the application has started, as an administrator would do it. The application reaches them through its production HTTP clients, so serialisation, headers, status handling and time-outs are part of what is tested. |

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

A specification can also take services away: `stopAnswering` makes one address or all addresses close the connection without an answer, the health address can report a failure, and the data service can answer like a gateway in front of a stopped service. `ExternalServices.SilentStarter` starts the application while nothing answers.

A controller, service or configuration class that is added to the application must also be added to `ApplicationSlice`. Otherwise it does not take part in these levels, and a specification that needs it fails at start-up.

### 2.2 Outside the scope of the automated tests

- The behaviour of the native queries of the event list on Oracle. The tests run them on H2.
- The application of the database changelog to the Oracle schema of an environment. The tests generate the Oracle statements without a database and apply the changelog to H2.
- The real AI Lab, the real data services and the BBH single sign-on.
- The start of the application with the BBH platform libraries while a service is not running. The specifications start the application of section 2.1, in which the single sign-on and the monitoring logger are replaced.
- The answer of the real services to the status check: `GET` on the registered health endpoint addresses of the data services and of IDF, and `GET` on the address of AI Lab.
- The correctness of generated SQL against real data.

These points are verified after a deployment, see the [installation and deployment guide](SETUP.md), section 7.4.

## 3. Frontend tests

The frontend has 32 specifications with 231 tests. They run in headless Chrome with Karma.

| Area | What it establishes |
|---|---|
| Page frame and routes | The tabs shown for each combination of permissions, the route guards |
| Chat | Sending a question, showing tables, messages and SQL, the domain picker, the history of conversations, feedback, export |
| GPM | Filters, sorting, paging, the reason shown for a failed event, the notice about services that are not responding, the dialog of an event with the stage pipeline, the communication path with its times and the details shown for a stage or a step |
| Admin | Prompt versions, metrics, the backend services with the dialog to add and change a service, the confirmation of a removal and the messages of a refused entry, the status of the services with its refresh every 30 seconds, and the domains with the dialog to add and change a domain, the confirmations before a domain is disabled or deleted and the deletion that is not offered for a domain with prompts |
| Services, pipes and helpers | The requests sent to the API, the formatting of dates and durations |

HTTP calls are replaced by the testing module of Angular; no application server is needed.

## 4. Running the tests

### 4.1 Backend

```bash
./gradlew clean check                                 # all levels and the coverage requirement
./gradlew :backend:test --tests '*SmokeSpec'          # one level only
./gradlew :backend:test --tests '*RegressionSpec'
./gradlew :backend:test --tests '*PerformanceSpec'
```

### 4.2 Frontend

```bash
CHROME_BIN=<path-to-chrome> ./gradlew :frontend:testAngular
```

The task is skipped when the environment variable `CHROME_BIN` does not point to an existing file. The Karma configuration starts the Chrome binary of the package `puppeteer`, which must be available to Node.js in the environment that runs the tests. In the directory `frontend`, the same tests run with `npm test`.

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

The build measures coverage with JaCoCo. The task `check` fails when fewer than 60% of the instructions of the production code are covered. Code generated by Lombok is excluded from the measurement.

| Measure | Required | Measured on 17 December 2026 |
|---|---|---|
| Instructions | 60% by `check` | 94% |
| Lines | 60% by the DevSecOps pipeline | 93% |
| Branches | not enforced | 87% |

The measured values come from a run of all 547 tests.

### 5.2 Frontend

Karma fails the test run when the coverage of statements, branches, functions or lines falls below 80%.

| Measure | Required | Measured on 17 December 2026 |
|---|---|---|
| Statements | 80% | 98% |
| Branches | 80% | 90% |
| Functions | 80% | 99% |
| Lines | 80% | 99% |

## 6. Performance limits

The performance specification measures the work of the application server itself: the access rules, the chat flow with its audit records, the queries of the event list and of the metrics, and the JSON mapping. AI Lab and the data service are the stand-ins of section 2.1 and the database is H2, so the figures say nothing about the duration of real requests.

The limits are set far above the measured values on purpose. A failure indicates a real regression and not a busy build machine.

| Scenario | Limit | Measured on 15 December 2026 |
|---|---|---|
| A page of the event list from an audit log of 20,000 events | 95th percentile below 1 s | About 90 ms |
| A filtered and sorted page of the event list | 95th percentile below 2 s | About 45 ms |
| Metrics of 30 days over 20,000 events | 95th percentile below 5 s | About 130 ms |
| The prompt versions of a domain with their use, from an audit log of 20,000 events | 95th percentile below 1 s | About 20 ms |
| An answer of 5,000 rows, cut to the first 50 rows for the chat and for the event details | Question below 10 s; event details 95th percentile below 2 s | Question about 0.2 s; details about 15 ms |
| 200 consecutive questions through the whole chat flow | 95th percentile below 1 s | About 30 ms |
| 40 users asking five questions each at the same time, with 50 ms in AI Lab and 20 ms in the data service | All 200 questions answered and recorded with their timings, 95th percentile below 5 s, total below 30 s | 95th percentile about 0.25 s, total about 1.1 s |

The measured values are printed to the output of the specification and appear in the test report.

## 7. Conventions for new tests

- Write backend specifications in Spock, with one behaviour per feature method and a name that states the expected behaviour.
- Use `where:` tables for variations of the same behaviour.
- Test a rule in a unit specification of the service that owns it, with Spock mocks for its collaborators.
- Add a case to `ApiContractRegressionSpec` whenever a change affects a JSON field, a status value or a request to AI Lab or to a data service.
- Add a case to `ChatFlowRegressionSpec` for every new way a request can end.
- Add a case to `ServiceAvailabilityRegressionSpec` for every further service the application calls: its row in the status and the message when it does not respond.
- Add a change of the database schema as a new file of the changelog, and extend `LiquibaseChangelogSpec` with the statements expected on Oracle.
- Extend `ApplicationSmokeSpec` when a new function becomes available over HTTP.
- Keep performance limits far above the measured values, and state the measured value in this guide.
- Write a Jasmine specification next to every new component, service and pipe of the frontend.
- Do not use real client names, account numbers, LAN IDs or credentials in test data.
- Do not disable a failing test. Correct the code or the test.
