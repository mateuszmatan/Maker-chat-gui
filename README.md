# Maker-chat GUI

| | |
|---|---|
| **Document** | Application overview |
| **Application** | `maker-chat-gui` (AIden) |
| **Applies to** | Version 1.0.0 |
| **Last updated** | 11 December 2026 |

## 1. Purpose

AIden is the web application of the BBH Maker-chat platform. A business user asks a question in plain language. The application has AI Lab translate the question into SQL, runs the SQL through the data service of the selected domain and presents the result as a table that can be sorted and exported.

This repository contains the complete application: the Angular user interface and the Spring Boot application server that serves it. The application server also owns everything that concerns the governance of the platform: the prompt versions of every domain, the users and their permissions, the usage metrics and the audit log of every request.

## 2. Position in the platform

```text
Business user
  |  question
  v
AIden GUI, browser        Angular application with the Chat, GPM and Admin tabs      frontend/
  |  REST API under /api
  v
AIden GUI, server         chat flow, prompt versions, users and roles,               backend/
  |                       metrics, audit log
  |-- Audit database (Oracle)
  |-- AI Lab Proxy  -->  LLM          question and active prompt of the domain, answered with SQL
  |-- Data services, one per database
  |     |-- Maker-chat Service KDB  -->  KDB
  |     |-- data service for Oracle
  |     `-- further data services
  `-- IDF                             prepared queries of the Fund Accounting domain
```

The components, the path of one question through them and the timing of every step are described in [Architecture and request flow](docs/ARCHITECTURE.md).

## 3. Capabilities

- **Chat.** Questions per domain, follow-up questions in the same conversation, the generated SQL shown with every answer, the history of earlier conversations, export of a result to CSV and Excel, and feedback on an answer.
- **Admin panel, prompts.** All prompt versions of a domain. A prompt is added as a new version, and any version can be made the active one. Every domain has exactly one active version, and every request to AI Lab carries the active version of its domain. A version that a request has used keeps its text: it cannot be deleted, and an edit of it is saved as a new version. A version that no request has used can still be edited or deleted.
- **Admin panel, users and roles.** Users with their permissions can be viewed, added, edited and disabled. AdminLite roles are mapped to configurations.
- **Admin panel, metrics.** Prompts per day, per user and per domain, the percentage of failed requests and the 95th percentile of the response time, in total and separately for AI Lab and for the data service.
- **GPM view (Global Production Management).** The event log as a table that can be sorted and filtered, with the LAN ID, the date and time of execution and the first 30 characters of the prompt. The details of an event show the processing stages as a pipeline and the whole communication path, with the result and the time of every measured step and with the details that explain a failure.
- **Several data services.** One data service per database. The service is selected by the domain of the question through configuration.
- **API description.** The REST API is published as OpenAPI 3.1 with an interactive Swagger UI.
- **One code base for two build environments.** The application builds inside the BBH network and, with one build property, on a workstation outside it.

## 4. Quick start

### 4.1 Outside the BBH network

```bash
gradle -PoutsideBbh :backend:bootRun
```

The command installs the frontend dependencies, builds the Angular application and starts the application server on `http://localhost:8080` with an in-memory database, demonstration data and local stand-ins for the single sign-on, AI Lab and the data service. No BBH system is contacted. Use `./gradlew` instead of `gradle` when the checkout contains the Gradle wrapper.

### 4.2 Inside the BBH network

```bash
./gradlew clean check :backend:bootWar
java -jar backend/build/libs/makerchat.war --spring.profiles.active=local
```

The first command runs the backend tests with the coverage requirement, builds the frontend and packages both into `backend/build/libs/makerchat.war`.

Prerequisites, configuration, the container image and the deployment pipelines are described in the [installation and deployment guide](docs/SETUP.md).

## 5. Repository layout

| Path | Content |
|---|---|
| `frontend/` | Angular application |
| `frontend/local-v6/` | Stand-ins for the BBH v6 component packages, used only by builds outside the BBH network |
| `backend/` | Spring Boot application server, packaged as a WAR |
| `backend/src/outsideBbh/` | Stand-ins for BBH platform libraries and the demonstration set-up, used only by builds outside the BBH network |
| `docs/` | Documentation |
| `build.gradle`, `settings.gradle`, `backend/build.gradle` | Gradle multi-module build |
| `Jenkinsfile*`, `config.yaml`, `helper.groovy`, `params.groovy` | Jenkins pipelines and their parameters |
| `Dockerfile`, `bc.yaml`, `deploy.yaml` | Container image and OpenShift templates |

## 6. Documentation

| Document | Content |
|---|---|
| [Architecture and request flow](docs/ARCHITECTURE.md) | Components, communication diagram, the path of a question with the time of each step, the presentation of that path in the GPM view |
| [Installation and deployment guide](docs/SETUP.md) | Prerequisites, build inside and outside the BBH network, configuration, local run, container image, deployment to OpenShift, operation and troubleshooting |
| [Backend guide](docs/BACKEND.md) | Structure of the application server, chat flow, data services, prompt versions, permissions, audit data, metrics |
| [Frontend guide](docs/FRONTEND.md) | Structure of the Angular application, views, use of the v6 component library, styling, local stand-ins |
| [API reference](docs/API.md) | All REST endpoints with requests, responses, errors and examples |
| [Testing guide](docs/TESTING.md) | Test levels, how to run them, coverage requirement, performance limits |

## 7. Technology

| Area | Choice |
|---|---|
| Language and runtime | Java 17, TypeScript 5.9 |
| Application server | Spring Boot 3.5 (Spring MVC, Spring Data JPA, WebClient), packaged as an executable WAR |
| User interface | Angular 20 with standalone components, BBH v6 component library, Bootstrap 5 |
| Audit database | Oracle; H2 for tests and for the local run outside the BBH network |
| API description | springdoc-openapi (OpenAPI 3.1, Swagger UI) |
| Build and delivery | Gradle multi-module build, Jenkins pipelines, OpenShift |
| Tests | Spock (Groovy) with JaCoCo coverage for the backend, Jasmine and Karma for the frontend |
