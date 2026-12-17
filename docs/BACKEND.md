# Backend Guide

| | |
|---|---|
| **Document** | Backend guide |
| **Application** | `maker-chat-gui` (AIden), module `backend` |
| **Applies to** | Version 1.0.0 |
| **Last updated** | 17 December 2026 |

## 1. Scope

This guide describes the application server of AIden: its structure, the rules it implements and the data it keeps. It is written for developers who maintain or extend the module `backend`. How to build and run the module is described in the [installation and deployment guide](SETUP.md); its REST API in the [API reference](API.md).

## 2. Responsibilities

The application server is a Spring Boot application packaged as an executable WAR. It

- serves the Angular application and the REST API under `/api`,
- runs the chat flow: it registers every question, obtains SQL from AI Lab, checks the SQL, has a backend service of the domain execute it and returns the result,
- owns the audit database with the event log, the domains, the prompt versions and the registry of backend services,
- provides the Admin panel and the GPM view with their data: prompt administration, metrics, registration of backend services, administration of the domains, event list and event details,
- reports the status of the services it calls and of the audit database.

The data services stay thin. They execute SQL and report their own duration; they hold no prompts, no users and no audit data. They are registered in the Admin panel, not in the configuration of the application server, see section 5.

The application server starts and stays in operation when a data service, IDF or AI Lab is not running, see section 14.

Users, their permissions and their roles are administered in AdminLite. The application server has no user administration; it reads the permissions of a user from the session of the BBH single sign-on, see section 6.

## 3. Structure

All production code is in the package `com.bbh.itss.makerchat` under `backend/src/main/java`.

| Package | Content |
|---|---|
| `config` | Web configuration, security filter chain, access rules by path (`AccessConfig`), HTTP clients |
| `config.db` | Data source, JPA configuration, the start-up check of the audit tables (`DbSchemaDiagnostics`) and the embedded database of the profile `local` (`EmbeddedAuditDatabaseConfig`) |
| `controller` | REST controllers of the chat functions: chat, chat history, export, feedback, user information |
| `controller.admin` | REST controllers of the Admin panel (`AdminController`) and of the GPM view (`GpmController`) |
| `controller.advice` | Error responses of the admin, GPM and feedback operations |
| `dto` | Request and response types. `dto.admin.AdminDtos` holds the types of the Admin panel and of the GPM view as records. |
| `entity` | JPA entities of the audit database. `entity.service` holds the registered backend service (`BackendService`), its type (`BackendServiceType`) and the rules for its addresses (`ServiceAddress`). |
| `repository` | Spring Data repositories |
| `service` | Chat flow (`ChatRequestService`), audit (`ChatAuditService`), history, export, feedback, users and domains |
| `service.admin` | Permissions (`AccessService`), prompt versions (`PromptAdminService`), registry of backend services (`BackendServiceRegistry`), domains (`DomainAdminService`), event list, metrics and event details (`EventLogService`, `EventPath`), status of the services (`ServiceStatusService`) |
| `service.api` | Clients of AI Lab (`ai_lab`), of the data services (`kdb`) and of IDF (`idf`) |
| `service.cron` | Loading and scheduled refresh of the dictionary of sensitive terms (`RefreshDLPSecureDataJob`) |
| `service.exception` | Exceptions of the chat flow |
| `validator` | Checks of generated SQL (`KdbSqlValidator`) and of SPARQL (`QueryValidator`) |
| `mapper`, `utils`, `monitoring` | Mapping of chat history, message helpers, log entry type |

| Source set | Content |
|---|---|
| `backend/src/main/resources` | `application.yaml`, the profile files, the database changelog `db/changelog` and `db/sample-data.sql`, the sample data of the embedded database |
| `backend/src/test/groovy` | Spock specifications, see the [testing guide](TESTING.md) |

## 4. Chat flow

The path of a question through all components, with the time of every step, is described in [Architecture and request flow](ARCHITECTURE.md). This section names the classes that implement it.

| Step | Class | What it does |
|---|---|---|
| Register the event | `ChatAuditService` | Creates the row in `FCT_EVENT_LOG` with a request identifier and the request timestamp. A first question opens a chat group; a follow-up question is added to its group. |
| Check the domain | `ChatRequestService` | A disabled domain takes no questions. The event is closed with the message of section 4.1; neither AI Lab nor a backend service is called. See section 8.1. |
| Select the route | `ChatRequestService`, `BackendServiceRegistry` | A domain with a registered SQL data service takes the AI Lab route. A domain with registered IDF services only is answered from prepared queries through IDF. A domain without a registered service receives the message that no backend service is registered, see section 5. |
| Select the prompt | `ChatRequestService`, `PromptAdminService.promptText` | The number of the active prompt version of the domain is read once and stored with the event before the question is sent. The text of that version goes to AI Lab. If no text is stored for it, the prompt built into `AIService` is used. |
| Generate SQL | `AIService`, `AIApiService` | One call to AI Lab with the question and the system prompt. Failures are classified, see section 4.2. |
| Check the SQL | `KdbSqlValidator` | A `SELECT` statement only, no data-modifying key word, no unresolved placeholder, no construct the database does not support. SQL that fails the check is not sent. |
| Execute the SQL | `KDBSqlService` | Sends the SQL to the data services of the domain in turn until one answers, see section 5 |
| Record the result | `ChatAuditService` | Stores the answer or the error message, the timestamps of every stage and the name of the backend service that answered or was asked last |
| Answer | `ChatRequestService` | Returns the first rows of the result, the SQL and the identifiers of the event and of the chat group |

### 4.1 Outcome of a request

A request that reaches the chat flow is answered with HTTP 200. The field `message` of the answer tells the user why no table was produced; the same text is stored in the event log.

| Outcome | Message to the user |
|---|---|
| Result table | none |
| The model rejects the question as a data modification | `REJECT: I cannot modify data. Only query data is allowed.` |
| The model rejects the question as out of scope | `REJECT: I don't have enough information to answer that request under the supported domain.` |
| The model rejects the question for its date range | `REJECT: A valid date range is required for your FX queries. ...` |
| AI Lab is not responding | `AI Lab is not responding (<reason>).` |
| AI Lab answers with an error | `Error occurred while generating the SQL query: <reason>` |
| The SQL fails the check | `The generated SQL was not sent to KDB. <reason>`, together with the SQL |
| No data service of the domain responds | `<name> is not responding (<reason>).` for every data service of the domain, together with the SQL. `<name>` is the registered name, for example `KDB service is not responding (Connection refused). KDB service standby is not responding (Connection refused).` |
| A data service or its database reports an error | `Error occurred during execution in KDB: <reason>`, together with the SQL |
| No IDF service of the domain responds | `<name> is not responding (<reason>).` for every IDF service of the domain |
| No backend service is registered for the domain | `No backend service is registered for this domain. An administrator can add one in the Admin panel under Services.` |
| The domain is disabled | `This domain is disabled and takes no questions. Start a new chat in another domain.` |
| No prepared query for the question | `Sorry, I don’t have any information on that topic right now.` |
| The request cannot be prepared | `Sorry, it looks like something went wrong during answer generation. (reference: Event ID <id>)` |

A service is not responding when it cannot be reached, when it does not answer within its time limit, or when it answers with HTTP 502, 503 or 504; for AI Lab also with HTTP 408. The reason names the cause in a few words, for example `Connection refused`, `Unknown host`, `no answer within 120 seconds` or `HTTP 503`. `ErrorMessages.notResponding` builds the message and `ErrorMessages.connectionFailure` the reason of a failed connection, so the wording is the same for every service.

### 4.2 Failures of AI Lab

`AIApiService` turns every failure of the AI Lab call into an `AiLabException` with a category and a message for the user.

| Category | Cause |
|---|---|
| `UNAUTHORIZED` | HTTP 401 or 403: AI Lab rejected the access token |
| `RATE_LIMITED` | HTTP 429 |
| `UNAVAILABLE` | HTTP 502 or 503 |
| `TIMEOUT` | No answer within `api.ai-lab.timeoutSeconds`, or HTTP 408 or 504 |
| `SERVER_ERROR` | Another status of the 5xx range |
| `CLIENT_ERROR` | Another status of the 4xx range |
| `CONNECTION` | AI Lab could not be reached |
| `INVALID_RESPONSE` | The answer could not be read |
| `EMPTY_SQL` | The answer contains no SQL |
| `UNEXPECTED` | Any other failure |

The categories `CONNECTION`, `TIMEOUT` and `UNAVAILABLE` mean that AI Lab is not responding. The user then receives the message `AI Lab is not responding (<reason>).` of section 4.1. For every other category the message starts with `Error occurred while generating the SQL query:`.

## 5. Backend services

The backend services answer the questions of the domains. They are registered at run time in the section Services of the Admin panel, or through the API, and stored in the table `DIM_BACKEND_SERVICE`. The configuration files of the application server hold no addresses of backend services.

| Type | `BackendServiceType` | Receives | Used for |
|---|---|---|---|
| SQL data service | `SQL` | The SQL that AI Lab generated, as described in section 5.1 | Domains with the AI Lab route |
| IDF service | `IDF` | Prepared SPARQL queries, and the request for the dictionary of sensitive terms | Domains with prepared queries, and the dictionary of section 10 |

`BackendServiceRegistry` keeps the registry:

| Method | Purpose |
|---|---|
| `list`, `add`, `edit`, `delete` | The operations of the Admin panel. `add` and `edit` check the name, the domain and both addresses, see section 5.3, and record the LAN ID of the administrator and the time. |
| `forDomain(domainId, type)` | The services of one type for a domain, in the order in which they were registered, see section 5.4 |
| `ofType(type)` | All services of one type, for the dictionary of sensitive terms |
| `all` | All services, for the status of section 14.2 |
| `labelFor(domainId, type)` | The names of the services of one type of a domain, for events recorded before the registry |

Every change is read with the next question. There is no cache, so a change needs no restart.

### 5.1 Contract of a data service

Every data service offers the same operation, so that the application server can address all of them in the same way.

| Item | Value |
|---|---|
| Request | `POST` to the registered REST endpoint address with the port of the service. The body is the SQL statement as plain text. |
| Header `X-Request-Id` | The request identifier of the event. The data service returns it as `traceId` and writes it to its log. |
| Response | JSON with the fields below, for success and for failure |
| Failure | HTTP 500 with the field `error` set |

| Field | Description |
|---|---|
| `dataTable` | Rows of the result. One object per row; the keys are the column names, the values are text. |
| `columns` | Column names in the order of the result |
| `executedSql` | The statement as received |
| `executedKdbSql` | The statement that was sent to the database |
| `error` | Reason of a failure |
| `traceId` | The value of `X-Request-Id` |
| `durationMs` | Time the data service spent on the request |
| `rowCount` | Number of rows |

The recommended address of the operation is `/api/<database>/query`, as in Maker-chat Service KDB (`/api/kdb/query`).

### 5.2 Behaviour of the client

- The application server waits at most `api.data-service-timeout` for an answer. A time-out, a failed connection and HTTP 502, 503 or 504 mean that the service is not responding; the next service of the domain is then asked. Every other error status ends the request with the error message of the data service. The messages are listed in section 4.1; the generated SQL is still returned to the user.
- An answer larger than 16 MB is refused.
- The time reported in `durationMs` and the round trip measured by the application server are both recorded. Their difference is shown in the GPM view as the time on the connection.

### 5.3 Addresses of a backend service

| Field | Rule (`ServiceAddress`) |
|---|---|
| REST endpoint address | `http://` or `https://` with a host, without user name, password or fragment. The port of the service is applied to it (`BackendService.endpoint()`). An address that names another port than the field `port` is rejected with HTTP 400. |
| Health endpoint address | A path is resolved against the scheme, host and port of the REST endpoint. A complete address follows the same rules as the REST endpoint; when it names a port it keeps it, for example for a management port, otherwise it receives the port of the service (`BackendService.health()`). |
| Name | Unique without regard to case, at most 100 characters. A taken name is rejected with HTTP 409. |

### 5.4 Several services in one domain

Several services of one type can serve a domain. `ChatRequestService` asks them in the order in which they were registered:

1. The service is asked. Its name is set on the event before the call.
2. When it does not respond (no connection, time-out, HTTP 502, 503 or 504), its message `<name> is not responding (<reason>).` is kept and the next service is asked.
3. Any other answer is final: a result table, and also an error of the data service or of its database. A database error is not repeated at the next service.
4. When no service responds, the kept messages are joined with a space and become the answer of the question.

The event stores the name of the service that answered, or of the last service that was asked, in `FCT_EVENT_LOG.BACKEND_SERVICE_NAME`. The GPM view uses it for the stage and the participants of the backend, see section 9.

## 6. Permissions and access rules

### 6.1 Permissions of a user

Users, their permissions and their roles are administered in AdminLite. The BBH single sign-on supplies the product permissions of the signed-in user with the session, and `AccessService.current()` derives from them what the user may do. The application server neither stores nor changes permissions.

| Result | Rule |
|---|---|
| `admin` | The product permissions contain the permission named by `access.admin-permission` |
| `gpm` | The user is an administrator, or the product permissions contain the permission named by `access.gpm-permission` |

Permission names are compared without regard to case. The two names default to `admin` and `gpm` and are set per environment to the names used in AdminLite.

A user who signs in for the first time receives a row in `DIM_USER_PROFILE`, to which the conversations and the events of the user refer. The column `PERMISSION_LIST` of that row is filled with `read` and has no effect on the access rules.

### 6.2 Rules by path

`AccessConfig` binds one rule to each group of restricted paths. A request that breaks a rule is answered with HTTP 403 and a problem document.

| Paths | Rule |
|---|---|
| `/api/admin/**` | Administrators only |
| `/api/gpm/**` | Users with access to the GPM view |
| All other paths under `/api` | Every signed-in user. The Angular application reads from `/api/access` which tabs to show. |

A rule for a new restricted area is added in `AccessConfig` as one further line with the paths and the condition.

## 7. Audit database

The application server reads and writes the following tables. It does not create or alter them in the environments; the database changelog describes the schema, see section 7.1.

| Table | Entity | Content |
|---|---|---|
| `FCT_EVENT_LOG` | `Event` | One row per question: request and session identifier, user, chat group, question, answer of the model, executed SQL, final answer or error message, the prompt version that was active, the name of the backend service (`BACKEND_SERVICE_NAME`) and the timestamps of the stages |
| `DIM_BACKEND_SERVICE` | `BackendService` | One row per registered backend service: name, type, domain, REST endpoint address, health endpoint address, port, and who registered and last changed it, with the times |
| `DIM_CHAT_GROUP` | `ChatGroup` | One row per conversation: user, domain, name |
| `DIM_CONFIGURATION_LIST` | `Config` | Prompt versions: domain, version number, system prompt, and the files of the configuration |
| `DIM_DOMAIN_REGISTRY` | `DomainRegistry` | Domains with their display name, the number of the active version and the time at which the domain was disabled (`DISABLED_TIMESTAMP`, empty for an enabled domain) |
| `DIM_USER_PROFILE` | `UserProfile` | One row per user who has signed in: LAN ID and name |
| `DIM_ROLE_PERMISSION_CONFIG_LOOKUP` | `UserRoleConfig` | Mapping of AdminLite roles to configurations. The application server reads it when it resolves the domains of a user and never writes it. |
| `DIM_USER_DOMAIN_HIST` | `UserDomain` | Domains resolved for a user at sign-on |
| `DIM_FEEDBACK_ISSUE_REASON` | `FeedbackIssueReason` | Reasons a user can select for negative feedback |
| `RESPONSE_FEEDBACK` | `ResponseFeedback` | Feedback on an answer, at most one per event |
| `DIM_CONFIGURATION`, `DIM_USER_DOMAIN_MAPPING` | `ActiveConfig`, `DremioUserRole` | Mapped for completeness; not used by the functions described in this guide |

The timestamps of an event are `REQUEST_TIMESTAMP`, `REQUEST_TO_LLM_TIMESTAMP`, `RESPONSE_FROM_LLM_TIMESTAMP`, `SQL_EXECUTION_TIMESTAMP`, `SQL_RESPONSE_TIMESTAMP` and `RESPONSE_TIMESTAMP`. The spans between them are explained in [Architecture and request flow](ARCHITECTURE.md), section "Timing".

The service registry added the table `DIM_BACKEND_SERVICE` and the column `FCT_EVENT_LOG.BACKEND_SERVICE_NAME`. The administration of the domains added the column `DIM_DOMAIN_REGISTRY.DISABLED_TIMESTAMP`. The other functions of the Admin panel and of the GPM view use the existing tables.

### 7.1 Database changelog

The schema is described by the Liquibase changelog `db/changelog/db.changelog-master.yaml`:

| File | Content | Database |
|---|---|---|
| `001-audit-schema-of-the-embedded-database.yaml` | The eleven tables that existed before the registry, as they are in the Oracle schema | H2 only (`dbms: h2`), so that the embedded database has the same tables |
| `002-backend-service-registry.yaml` | `DIM_BACKEND_SERVICE` with the primary key, the unique name and an index on the domain; the column `BACKEND_SERVICE_NAME` of `FCT_EVENT_LOG` | Every database |
| `003-domain-administration.yaml` | The column `DISABLED_TIMESTAMP` of `DIM_DOMAIN_REGISTRY`; one update that disables every domain other than Foreign Exchange (2) and Fund Accounting Central Pricing (3), the two domains the chat offered before the domains were administered | Every database |

A further change of the schema is added as a new file with new change sets; an applied change set is never edited. The changelog is applied at start-up in two cases only. For the embedded database, `EmbeddedAuditDatabaseConfig` applies it whatever the settings, so the profile `local` always has its tables. For any other database, Liquibase runs only when `spring.liquibase.enabled` is set to `true`, which is `false` in `application.yaml` and is set by the tests that use the configuration of Spring Boot. In the environments the changelog is applied by an account that may change the schema, as described in the [installation and deployment guide](SETUP.md), section 4.7. With the embedded database, Hibernate validates the entities against the tables that Liquibase created (`hibernate.hbm2ddl.auto=validate`), so a difference between the entities and the changelog stops the start.

## 8. Domains and prompt versions

### 8.1 Domains

The domains are the rows of `DIM_DOMAIN_REGISTRY`. `DomainAdminService` administers them for the section Domains of the Admin panel, and `DomainService` reads the enabled ones for the chat.

| Rule | Implementation |
|---|---|
| A domain is added at run time | `add` stores the display name and records the LAN ID of the administrator and the time. The identifier is assigned by the identity column `DOMAIN_ID`. The domain is enabled unless the request says otherwise. |
| Names are unique | `add` and `edit` remove leading and trailing spaces and answer HTTP 409 when another domain has the same name, compared without regard to case. |
| Every domain can be disabled | `edit` sets `DISABLED_TIMESTAMP`; enabling clears it. A domain is enabled while the column is empty. The prompt versions, the backend services and the events of a disabled domain are kept. |
| A disabled domain is not visible in the chat | `DomainService` returns only the enabled domains, so the chat does not offer a disabled one. `ChatRequestService` refuses a question that still reaches a disabled domain, for example from a browser that loaded the list earlier, and records the event with the message of section 4.1. |
| A domain with prompts cannot be deleted | `delete` answers HTTP 409 when the domain has a prompt version in `DIM_CONFIGURATION_LIST` or an event in `FCT_EVENT_LOG`. Such a domain can only be disabled. The list marks the other domains with `deletable`. |
| A deleted domain takes its services with it | `delete` removes the backend services registered for the domain together with the domain. |
| The list shows the use of a domain | `list` returns every domain with its state, the number of its prompt versions, the number of prompts from users and the time of the last one, and the names of its backend services. It reads the events, the versions and the services with one grouped query each, whatever the number of domains. |

A change takes effect with the next request; there is no cache. The Angular application reads the domains of the chat when the page is loaded, so a user sees a new or disabled domain after loading the page again.

Conversations of a disabled domain remain in the history of the user and in the GPM view. The chat does not open such a conversation while the domain is disabled.

### 8.2 Prompt versions

`PromptAdminService` implements the rules for the prompts of a domain.

| Rule | Implementation |
|---|---|
| A new prompt is a new version | `add` stores the prompt with the next version number of the domain: one more than the highest number among the stored versions and the versions that events refer to. The files of the latest configuration are carried over. |
| One active version per domain | The number of the active version is the single value `ACTIVE_CONFIG_VERSION` of the domain in `DIM_DOMAIN_REGISTRY`. `activate` replaces it, so two versions of a domain can never be active together. |
| Requests use the active version | Every request reads the number of the active version once and sends the text of that version to AI Lab. A change of the active version takes effect with the next question; no restart is needed. |
| The version in use is recorded | The event stores the number of the version before the question is sent to AI Lab. The GPM view shows it in the metadata of the event. |
| A used version keeps its text | A version is used as soon as an event refers to it, whatever the outcome of the request. `edit` and `delete` answer HTTP 409 for a used version, and the list of versions marks it with `used`. A changed text is stored with `add` as a new version; the Admin panel does this when a used version is edited. |
| An unused version can be corrected | `edit` replaces the text of a version that no event refers to and records who changed it and when. `delete` removes such a version. |
| The active version cannot be deleted | `delete` answers HTTP 409 for the active version. Another version must be activated first. |

An event refers to a prompt version by the domain of its chat group and the version number in `ACTIVE_CONFIG_VERSION`. A used version can be neither changed nor deleted, and its number is never assigned to another text. The version that an event points to therefore holds the text that was sent to AI Lab for that event. The rule is checked when a change is requested, and a version counts as used from the moment the event stores its number, which happens before the question is sent. An event without a version number, for example a question answered from the prepared Fund Accounting queries, does not mark a version as used.

## 9. Event list, event details and metrics

`EventLogService` reads the event log for the GPM view and for the metrics of the Admin panel.

- **Event list.** One native query with the filters LAN ID, text of the prompt, period and "failed only", with sorting and paging in the database. Without a period it covers the last 30 days.
- **Failed.** An event counts as failed when its final answer is not a data table, that is when the stored answer is missing or is a message. The event list returns the first 200 characters of that message as `failure`, so the GPM view shows the reason without opening the event.
- **Event details.** `EventPath` derives the communication path of one event from its row: every message between the business user, the browser, the application server, AI Lab, the backend service and the database, with its result, its time where one was measured and the details that explain a failure. The backend service is named by `BACKEND_SERVICE_NAME` of the event; for events recorded before the registry, by the names of the data services of the domain or as `IDF`. A question in a domain without a registered service ends at the step "Registers the event and looks for a backend service of the domain", and a question in a disabled domain at the step "Registers the event and finds the domain disabled". The stages of the pipeline are sums over the steps of the path. A result table is cut to its first 50 rows.
- **Metrics.** Prompts, failures, failure percentage and the 95th percentile of the total time, in total, per day, per user and per domain, and the 95th percentile of the AI Lab round trip and of the data service round trip. The 95th percentile is the value at the position `ceil(0.95 × n)` of the sorted times. One request evaluates at most the 100,000 most recent events of the period.

## 10. Other components

| Component | Description |
|---|---|
| Domains of a user | `DomainService` returns the enabled domains of `DIM_DOMAIN_REGISTRY` with the names stored there, see section 8.1. The lookup of the user's roles in AdminLite is prepared and not yet connected: a fixed set of roles is used for every user, and a fixed list of users is limited to the Foreign Exchange domain. |
| Domain context | `UserDomainContextService` keeps the domains resolved for a user in memory. The context is filled when the Angular application reads `/api/user/info` and is lost when the application server stops. A question from a user without a context ends with the general error message. With more than one instance, a question could reach an instance that does not hold the context of the user; the Deployment runs one replica. |
| Chat history | `ChatHistoryService` returns the conversations of the signed-in user and the events of one conversation. |
| Export | `ExportService` writes all rows of a stored result as CSV or as an Excel workbook. Text that represents a number or a date becomes a numeric or date cell in Excel. |
| Feedback | `ResponseFeedbackService` stores one rating per event. A second rating is answered with HTTP 409. |
| Sensitive terms | `RefreshDLPSecureDataJob` loads a dictionary of sensitive terms through `DlpSpringService` and `IDFSensitiveDataService`: in the background once the application server has started, and by a job scheduled for every full hour. `IDFSensitiveDataService` asks the registered IDF services in the order of their registration at the path `api.idf-service.endpoint.querySensitiveData` of their host and port, until one answers. The start-up does not wait for IDF. Until an IDF service has answered, or while none is registered, the dictionary holds only the term built into the application, and the request is repeated every 60 seconds. The dictionary feeds the BBH data loss prevention library. The chat flow does not call the library at present. |

## 11. Error responses

| Operations | Form of an error |
|---|---|
| Admin panel and GPM view | Problem document according to RFC 9457 (`application/problem+json`) with `status`, `title`, `detail` and `instance`. Validation errors name the field in `detail`. |
| Access rules | Problem document with HTTP 403 |
| Chat | HTTP 200 with the reason in the field `message`, see section 4.1 |
| Feedback | Plain text; HTTP 409 for a second rating |
| Any other failure | Standard error body of the framework |

## 12. API description

The REST API is described with springdoc-openapi. The operations of the Admin panel and of the GPM view carry a summary and belong to the groups "Admin panel" and "GPM view". The document is served at `/v3/api-docs`, Swagger UI at `/swagger-ui.html`.

## 13. Conventions

- Lombok for constructors, accessors and logging; Java records for request and response types.
- Constructor injection with `@RequiredArgsConstructor`.
- No comments in the code. Names of classes, methods, constants and tests carry the intent.
- Business rules belong to the services; controllers only map requests to service calls.
- An error that a caller can act on is raised as `ResponseStatusException` with a message for the user.
- Every change is accompanied by Spock specifications, see the [testing guide](TESTING.md).
- Dependencies are kept to what the code uses. Versions are declared once in `backend/build.gradle`.

## 14. Start-up and availability of the called services

### 14.1 Start-up

The application server needs its own configuration and the audit database to start. It does not wait for any other service.

| Dependency | At start-up | While running |
|---|---|---|
| Audit database | Required. With Oracle, the password is read from the BBH password store and the tables must exist, including the changes of the changelog. With the embedded database, Liquibase creates the tables and the sample data is loaded in the memory of the process, see section 14.3. | Every request reads and writes audit data |
| SQL data services | Not called | Called for every question of their domains |
| AI Lab | Not called | Called for every question of a domain with a SQL data service |
| IDF services | Not called by the start-up. The dictionary of sensitive terms is requested in the background once the application server is ready, see section 10. | Called for the prepared queries of their domains |

A service that is not responding affects only the questions that need it. When another service of the same type is registered for the domain, it is asked next, see section 5.4. Otherwise the question ends with the message of section 4.1, and the event is recorded as failed with that message. No stand-in and no separate configuration takes the place of a service that is not running.

### 14.2 Status of the services

`ServiceStatusService.current()` returns one row for every registered backend service, then one each for AI Lab, the audit database and the dictionary of sensitive terms. `AdminController` serves the rows at `/api/admin/services` and `GpmController` at `/api/gpm/services`.

| Row | Key | Check |
|---|---|---|
| Backend service | `service:<id>` | `GET` on the health endpoint address of the service (`BackendService.health()`); the row carries the identifier of the service as `serviceId` |
| AI Lab | `ai-lab` | `GET` on `api.ai-lab.url` with the HTTP client of the AI Lab calls |
| Audit database | `database` | A connection is opened and validated; the detail names the database product and its version |
| DLP dictionary | `dlp-dictionary` | Up once `RefreshDLPSecureDataJob` has loaded the dictionary; the detail gives the number of entries, or the reason of the last failed request |

- A service is up when it answers with an HTTP status below 500 within `api.status-check-timeout`. The check establishes that the service is reached and answers; it sends no question and no SQL.
- The services are asked at the same time, so one check takes at most the time limit of a single service.
- A check is made when the status is requested. Its result is reused for `api.status-check-reuse`, so several users who watch the status cause one check. A registration, a change of a name or of a health address, or a removal causes a new check at the next request.
- The time of the last response of every row is kept in memory since the start. A change between up and not responding is written to the log with the prefix `[SERVICE-STATUS]`.

### 14.3 Embedded audit database

The audit database is embedded when `db.audit.url` starts with `jdbc:h2:mem:` (`DbProperties.isEmbedded()`), which is the case in the profile `local`.

| Class | Behaviour for the embedded database |
|---|---|
| `EmbeddedAuditDatabaseConfig` | Provides the data source in place of `DataSourceConfig`, which is then not created, so the BBH password store is not read. After the tables exist it runs `db/sample-data.sql`, which also registers sample backend services on `localhost`, and assigns the conversations of the sample user `LOCAL01` to the user of `auth2.properties.userProfile.webId`. |
| `EmbeddedAuditDatabaseConfig`, Liquibase | Creates the tables from the changelog of section 7.1 before the persistence layer starts. Its bean `liquibase` exists for the embedded database only and is independent of `spring.liquibase.enabled`. |
| `JpaConfig` | Has Hibernate validate the entities against the tables |
| `DbSchemaDiagnostics` | Checks the tables as for Oracle and leaves out the query of the Oracle session context |

The script is bound to the URL prefix of the embedded database, and the change sets of the existing tables to H2. With any other URL the application server behaves as described in section 7 and changes no database object unless `spring.liquibase.enabled` is set to `true`. H2 is a development dependency of the build (`developmentOnly`) and is not part of the WAR; see the [installation and deployment guide](SETUP.md), section 5.
