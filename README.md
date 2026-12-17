# Maker-chat GUI

| | |
|---|---|
| **Document** | Application overview |
| **Application** | `maker-chat-gui` (AIden) |
| **Applies to** | Version 1.0.0 |
| **Last updated** | 17 December 2026 |

## 1. Purpose

AIden is the web application of the BBH Maker-chat platform. A business user asks a question in plain language. The application has AI Lab translate the question into SQL, runs the SQL through a data service of the selected domain and presents the result as a table that can be sorted and exported.

This repository contains the complete application: the Angular user interface and the Spring Boot application server that serves it. The application server also owns everything that concerns the governance of the platform: the domains, the prompt versions of every domain, the registry of the backend services, the usage metrics, the audit log of every request and the status of the services it calls. Users, their permissions and their roles are administered in AdminLite and are not part of this application.

## 2. Position in the platform

```text
Business user
  |  question
  v
AIden GUI, browser        Angular application with the Chat, GPM and Admin tabs      frontend/
  |  REST API under /api
  v
AIden GUI, server         chat flow, prompt versions, metrics, audit log,            backend/
  |                       registry of backend services
  |-- Audit database (Oracle; H2 in memory on a workstation)
  |-- AI Lab Proxy  -->  LLM          question and active prompt of the domain, answered with SQL
  `-- Backend services, registered in the Admin panel, several per domain
        |-- SQL data services, one per database
        |     |-- Maker-chat Service KDB  -->  KDB
        |     `-- further data services, for example for Oracle
        `-- IDF services                prepared queries of the Fund Accounting domain
```

The components, the path of one question through them and the timing of every step are described in [Architecture and request flow](docs/ARCHITECTURE.md).

## 3. Capabilities

- **Chat.** Questions per domain, follow-up questions in the same conversation, the generated SQL shown with every answer, the history of earlier conversations, export of a result to CSV and Excel, and feedback on an answer.
- **Admin panel, prompts.** All prompt versions of a domain. A prompt is added as a new version, and any version can be made the active one. Every domain has exactly one active version, and every request to AI Lab carries the active version of its domain. A version that a request has used keeps its text: it cannot be deleted, and an edit of it is saved as a new version. A version that no request has used can still be edited or deleted.
- **Admin panel, metrics.** Prompts per day, per user and per domain, the percentage of failed requests and the 95th percentile of the response time, in total and separately for AI Lab and for the data service.
- **Admin panel, services.** Backend services are added with **Add service** (name, type, domain, REST endpoint address, health endpoint address and port), changed and removed at run time, without a change of the configuration or a restart. Every backend service, AI Lab, the audit database and the dictionary of sensitive terms are shown with a green or red status, the time of the last response and the response time.
- **Admin panel, domains.** Domains are added with **Add domain**, renamed, disabled and enabled at run time. A disabled domain is not offered in the chat and takes no questions; its prompts, services and events are kept. A domain can be deleted only while it has neither prompt versions nor prompts from users; a domain with prompts can only be disabled. The table shows for every domain its state, its active prompt version, the time of its last prompt and its backend services.
- **GPM view (Global Production Management).** The event log as a table that can be sorted and filtered, with the LAN ID, the date and time of execution and the first 30 characters of the prompt. A failed event shows the reason of its failure, and a notice above the table names the services that are not responding. The details of an event show the processing stages as a pipeline and the whole communication path, with the result and the time of every measured step and with the details that explain a failure.
- **Several backend services.** One data service per database, and several services in one domain. The services of a domain are asked in the order in which they were registered; when one does not respond, the next one is asked. The registry is stored in the audit database, whose structure is described by a Liquibase changelog.
- **Independent start.** The application starts and stays in operation when a data service, IDF or AI Lab is not running. A question that needs such a service is answered with the message that the service is not responding, and a question in a domain without a registered service with the message that one can be added in the Admin panel.
- **Access by AdminLite permission.** The Admin panel and the GPM view open for users whose session carries the corresponding permission. The names of the two permissions are configurable.
- **API description.** The REST API is published as OpenAPI 3.1 with an interactive Swagger UI.

## 4. Quick start

The application is built and run inside the BBH network. The build resolves its Java libraries, its Gradle plugins and its npm packages, including the `@v6` component library, from the BBH repositories.

```bash
./gradlew clean check :backend:bootWar
./gradlew :backend:bootRun --args="--spring.profiles.active=local"
```

The first command runs the backend tests with the coverage requirement, builds the frontend and packages both into `backend/build/libs/makerchat.war`. The second command builds the frontend when its sources have changed, copies it into the backend and starts the application server on `http://localhost:8080` with the profile `local`. This profile keeps the audit data in an H2 database in memory, which Liquibase creates and the sample data fills at every start, and it needs no other service to be running.

After the first deployment of this version to an environment, apply the database changelog, register the backend services of the environment in the Admin panel and check its domains there, as described in the [installation and deployment guide](docs/SETUP.md), sections 4.3, 4.7 and 4.8.

Prerequisites, configuration, the container image and the deployment pipelines are described in the [installation and deployment guide](docs/SETUP.md).

## 5. Repository layout

| Path | Content |
|---|---|
| `frontend/` | Angular application |
| `backend/` | Spring Boot application server, packaged as a WAR |
| `docs/` | Documentation |
| `build.gradle`, `settings.gradle`, `backend/build.gradle` | Gradle multi-module build |
| `Jenkinsfile*`, `config.yaml`, `helper.groovy`, `params.groovy` | Jenkins pipelines and their parameters |
| `Dockerfile`, `bc.yaml`, `deploy.yaml` | Container image and OpenShift templates |

## 6. Documentation

| Document | Content |
|---|---|
| [Architecture and request flow](docs/ARCHITECTURE.md) | Components, communication diagram, the path of a question with the time of each step, the presentation of that path in the GPM view |
| [Installation and deployment guide](docs/SETUP.md) | Prerequisites, build, configuration, local run, container image, deployment to OpenShift, operation and troubleshooting |
| [Backend guide](docs/BACKEND.md) | Structure of the application server, chat flow, backend services and their registry, domains and prompt versions, permissions, audit data and database changelog, metrics |
| [Frontend guide](docs/FRONTEND.md) | Structure of the Angular application, views, use of the v6 component library, styling |
| [API reference](docs/API.md) | All REST endpoints with requests, responses, errors and examples |
| [Testing guide](docs/TESTING.md) | Test levels, how to run them, coverage requirement, performance limits |

The diagrams are kept in the documents as source in Mermaid notation. The documentation contains no image files.

## 7. Technology

| Area | Choice |
|---|---|
| Language and runtime | Java 17, TypeScript 5.9 |
| Application server | Spring Boot 3.5 (Spring MVC, Spring Data JPA, WebClient), packaged as an executable WAR |
| User interface | Angular 20 with standalone components, BBH v6 component library, Bootstrap 5 |
| Audit database | Oracle; H2 in memory for the profile `local` and for the automated tests; schema changes as a Liquibase changelog |
| API description | springdoc-openapi (OpenAPI 3.1, Swagger UI) |
| Build and delivery | Gradle multi-module build, Jenkins pipelines, OpenShift |
| Tests | Spock (Groovy) with JaCoCo coverage for the backend, Jasmine and Karma for the frontend |
