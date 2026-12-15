# Backend Guide

| | |
|---|---|
| **Document** | Backend guide |
| **Application** | `maker-chat-gui` (AIden), module `backend` |
| **Applies to** | Version 1.0.0 |
| **Last updated** | 15 December 2026 |

## 1. Scope

This guide describes the application server of AIden: its structure, the rules it implements and the data it keeps. It is written for developers who maintain or extend the module `backend`. How to build and run the module is described in the [installation and deployment guide](SETUP.md); its REST API in the [API reference](API.md).

## 2. Responsibilities

The application server is a Spring Boot application packaged as an executable WAR. It

- serves the Angular application and the REST API under `/api`,
- runs the chat flow: it registers every question, obtains SQL from AI Lab, checks the SQL, has the data service of the domain execute it and returns the result,
- owns the audit database with the event log and the prompt versions,
- provides the Admin panel and the GPM view with their data: prompt administration, metrics, event list and event details,
- reports the status of the services it calls and of the audit database.

The data services stay thin. They execute SQL and report their own duration; they hold no prompts, no users and no audit data.

The application server starts and stays in operation when a data service, IDF or AI Lab is not running, see section 14.

Users, their permissions and their roles are administered in AdminLite. The application server has no user administration; it reads the permissions of a user from the session of the BBH single sign-on, see section 6.

## 3. Structure

All production code is in the package `com.bbh.itss.makerchat` under `backend/src/main/java`.

| Package | Content |
|---|---|
| `config` | Web configuration, security filter chain, access rules by path (`AccessConfig`), registry of data services (`BackendProperties`), HTTP clients |
| `config.db` | Data source, JPA configuration, the start-up check of the audit tables (`DbSchemaDiagnostics`) and the embedded database of the profile `local` (`EmbeddedAuditDatabaseConfig`) |
| `controller` | REST controllers of the chat functions: chat, chat history, export, feedback, user information |
| `controller.admin` | REST controllers of the Admin panel (`AdminController`) and of the GPM view (`GpmController`) |
| `controller.advice` | Error responses of the admin, GPM and feedback operations |
| `dto` | Request and response types. `dto.admin.AdminDtos` holds the types of the Admin panel and of the GPM view as records. |
| `entity` | JPA entities of the audit database |
| `repository` | Spring Data repositories |
| `service` | Chat flow (`ChatRequestService`), audit (`ChatAuditService`), history, export, feedback, users and domains |
| `service.admin` | Permissions (`AccessService`), prompt versions (`PromptAdminService`), event list, metrics and event details (`EventLogService`, `EventPath`), status of the services (`ServiceStatusService`) |
| `service.api` | Clients of AI Lab (`ai_lab`), of the data services (`kdb`) and of IDF (`idf`) |
| `service.cron` | Loading and scheduled refresh of the dictionary of sensitive terms (`RefreshDLPSecureDataJob`) |
| `service.exception` | Exceptions of the chat flow |
| `validator` | Checks of generated SQL (`KdbSqlValidator`) and of SPARQL (`QueryValidator`) |
| `mapper`, `utils`, `monitoring` | Mapping of chat history, message helpers, log entry type |

| Source set | Content |
|---|---|
| `backend/src/main/resources` | `application.yaml`, the profile files and `db/sample-data.sql`, the sample data of the embedded database |
| `backend/src/test/groovy` | Spock specifications, see the [testing guide](TESTING.md) |

## 4. Chat flow

The path of a question through all components, with the time of every step, is described in [Architecture and request flow](ARCHITECTURE.md). This section names the classes that implement it.

| Step | Class | What it does |
|---|---|---|
| Register the event | `ChatAuditService` | Creates the row in `FCT_EVENT_LOG` with a request identifier and the request timestamp. A first question opens a chat group; a follow-up question is added to its group. |
| Select the route | `ChatRequestService`, `BackendProperties` | A domain with a registered data service takes the AI Lab route. The Fund Accounting domain is answered from prepared queries through IDF. Any other domain receives the message that no information is available. |
| Select the prompt | `ChatRequestService`, `PromptAdminService.promptText` | The number of the active prompt version of the domain is read once and stored with the event before the question is sent. The text of that version goes to AI Lab. If no text is stored for it, the prompt built into `AIService` is used. |
| Generate SQL | `AIService`, `AIApiService` | One call to AI Lab with the question and the system prompt. Failures are classified, see section 4.2. |
| Check the SQL | `KdbSqlValidator` | A `SELECT` statement only, no data-modifying key word, no unresolved placeholder, no construct the database does not support. SQL that fails the check is not sent. |
| Execute the SQL | `KDBSqlService` | Sends the SQL to the data service of the domain, see section 5 |
| Record the result | `ChatAuditService` | Stores the answer or the error message and the timestamps of every stage |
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
| The data service is not responding | `<name> service is not responding (<reason>).`, together with the SQL. `<name>` is the label of the data service, for example `KDB service is not responding (Connection refused).` |
| The data service or the database reports an error | `Error occurred during execution in KDB: <reason>`, together with the SQL |
| IDF is not responding | `IDF service is not responding (<reason>).` |
| No information for the domain or the question | `Sorry, I don’t have any information on that topic right now.` |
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

## 5. Data services

There is one data service per database. `BackendProperties` reads the registry from the configuration:

```yaml
api:
  backends:
    kdb:
      label: KDB
      url: <address of the query operation>
      domains: [2]
```

`forDomain(domainId)` returns the data service of a domain, `labelFor(domainId)` its name for the GPM view and the Admin panel. How to register a further data service is described in the [installation and deployment guide](SETUP.md), section 4.3.

### 5.1 Contract of a data service

Every data service offers the same operation, so that the application server can address all of them in the same way.

| Item | Value |
|---|---|
| Request | `POST` to the configured address. The body is the SQL statement as plain text. |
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

- The application server waits at most `api.data-service-timeout` for an answer. A time-out, a failed connection and HTTP 502, 503 or 504 end the request with the message that the service is not responding. Every other error status ends it with the error message of the data service. The messages are listed in section 4.1; the generated SQL is still returned to the user.
- An answer larger than 16 MB is refused.
- The time reported in `durationMs` and the round trip measured by the application server are both recorded. Their difference is shown in the GPM view as the time on the connection.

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

The application server reads and writes the following tables. It does not create or alter them; schema changes are made in the database first.

| Table | Entity | Content |
|---|---|---|
| `FCT_EVENT_LOG` | `Event` | One row per question: request and session identifier, user, chat group, question, answer of the model, executed SQL, final answer or error message, the prompt version that was active, and the timestamps of the stages |
| `DIM_CHAT_GROUP` | `ChatGroup` | One row per conversation: user, domain, name |
| `DIM_CONFIGURATION_LIST` | `Config` | Prompt versions: domain, version number, system prompt, and the files of the configuration |
| `DIM_DOMAIN_REGISTRY` | `DomainRegistry` | Domains with their display name and the number of the active version |
| `DIM_USER_PROFILE` | `UserProfile` | One row per user who has signed in: LAN ID and name |
| `DIM_ROLE_PERMISSION_CONFIG_LOOKUP` | `UserRoleConfig` | Mapping of AdminLite roles to configurations. The application server reads it when it resolves the domains of a user and never writes it. |
| `DIM_USER_DOMAIN_HIST` | `UserDomain` | Domains resolved for a user at sign-on |
| `DIM_FEEDBACK_ISSUE_REASON` | `FeedbackIssueReason` | Reasons a user can select for negative feedback |
| `RESPONSE_FEEDBACK` | `ResponseFeedback` | Feedback on an answer, at most one per event |
| `DIM_CONFIGURATION`, `DIM_USER_DOMAIN_MAPPING` | `ActiveConfig`, `DremioUserRole` | Mapped for completeness; not used by the functions described in this guide |

The timestamps of an event are `REQUEST_TIMESTAMP`, `REQUEST_TO_LLM_TIMESTAMP`, `RESPONSE_FROM_LLM_TIMESTAMP`, `SQL_EXECUTION_TIMESTAMP`, `SQL_RESPONSE_TIMESTAMP` and `RESPONSE_TIMESTAMP`. The spans between them are explained in [Architecture and request flow](ARCHITECTURE.md), section "Timing".

The Admin panel and the GPM view were built on the existing tables. They need no additional table or column.

## 8. Prompt versions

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
- **Event details.** `EventPath` derives the communication path of one event from its row: every message between the business user, the browser, the application server, AI Lab, the data service and the database, with its result, its time where one was measured and the details that explain a failure. The stages of the pipeline are sums over the steps of the path. A result table is cut to its first 50 rows.
- **Metrics.** Prompts, failures, failure percentage and the 95th percentile of the total time, in total, per day, per user and per domain, and the 95th percentile of the AI Lab round trip and of the data service round trip. The 95th percentile is the value at the position `ceil(0.95 × n)` of the sorted times. One request evaluates at most the 100,000 most recent events of the period.

## 10. Other components

| Component | Description |
|---|---|
| Domains of a user | `DomainService` returns the domains Foreign Exchange and Fund Accounting Central Pricing. The lookup of the user's roles in AdminLite is prepared and not yet connected: a fixed set of roles is used for every user, and a fixed list of users is limited to the Foreign Exchange domain. |
| Domain context | `UserDomainContextService` keeps the domains resolved for a user in memory. The context is filled when the Angular application reads `/api/user/info` and is lost when the application server stops. A question from a user without a context ends with the general error message. With more than one instance, a question could reach an instance that does not hold the context of the user; the Deployment runs one replica. |
| Chat history | `ChatHistoryService` returns the conversations of the signed-in user and the events of one conversation. |
| Export | `ExportService` writes all rows of a stored result as CSV or as an Excel workbook. Text that represents a number or a date becomes a numeric or date cell in Excel. |
| Feedback | `ResponseFeedbackService` stores one rating per event. A second rating is answered with HTTP 409. |
| Sensitive terms | `RefreshDLPSecureDataJob` loads a dictionary of sensitive terms from IDF through `DlpSpringService`: in the background once the application server has started, and by a job scheduled for every full hour. The start-up does not wait for IDF. Until IDF has answered, the dictionary holds only the term built into the application, and the request is repeated every 60 seconds. The dictionary feeds the BBH data loss prevention library. The chat flow does not call the library at present. |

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
| Audit database | Required. With Oracle, the password is read from the BBH password store and the tables must exist. With the embedded database, the tables and the sample data are created in the memory of the process, see section 14.3. | Every request reads and writes audit data |
| Data services | Not called | Called for every question of their domains |
| AI Lab | Not called | Called for every question of a domain with a data service |
| IDF | Not called by the start-up. The dictionary of sensitive terms is requested in the background once the application server is ready, see section 10. | Called for the prepared queries of the Fund Accounting domain |

A service that is not responding affects only the questions that need it. Such a question ends with the message of section 4.1, and the event is recorded as failed with that message. No replacement service and no separate configuration takes the place of a service that is not running.

### 14.2 Status of the services

`ServiceStatusService.current()` returns one row for every data service that serves a domain, for IDF, for AI Lab, for the audit database and for the dictionary of sensitive terms. `AdminController` serves the rows at `/api/admin/services` and `GpmController` at `/api/gpm/services`.

| Row | Key | Check |
|---|---|---|
| Data service | `backend:<name>` | `GET` on the path `/actuator/health` of the host of the configured address |
| IDF service | `idf` | `GET` on the path `/actuator/health` of the host of `api.idf-service.baseUrl` |
| AI Lab | `ai-lab` | `GET` on `api.ai-lab.url` with the HTTP client of the AI Lab calls |
| Audit database | `database` | A connection is opened and validated; the detail names the database product and its version |
| DLP dictionary | `dlp-dictionary` | Up once `RefreshDLPSecureDataJob` has loaded the dictionary; the detail gives the number of entries, or the reason of the last failed request |

- A service is up when it answers with an HTTP status below 500 within `api.status-check-timeout`. The check establishes that the service is reached and answers; it sends no question and no SQL.
- The services are asked at the same time, so one check takes at most the time limit of a single service.
- A check is made when the status is requested. Its result is reused for `api.status-check-reuse`, so several users who watch the status cause one check.
- The time of the last response of every row is kept in memory since the start. A change between up and not responding is written to the log with the prefix `[SERVICE-STATUS]`.

### 14.3 Embedded audit database

The audit database is embedded when `db.audit.url` starts with `jdbc:h2:mem:` (`DbProperties.isEmbedded()`), which is the case in the profile `local`.

| Class | Behaviour for the embedded database |
|---|---|
| `EmbeddedAuditDatabaseConfig` | Provides the data source in place of `DataSourceConfig`, which is then not created, so the BBH password store is not read. After the tables exist it runs `db/sample-data.sql` and assigns the conversations of the sample user `LOCAL01` to the user of `auth2.properties.userProfile.webId`. |
| `JpaConfig` | Has Hibernate create the tables from the entities |
| `DbSchemaDiagnostics` | Checks the tables as for Oracle and leaves out the query of the Oracle session context |

Both the creation of tables and the script are bound to the URL prefix of the embedded database. With any other URL the application server behaves as described in section 7 and changes no database object. H2 is a development dependency of the build (`developmentOnly`) and is not part of the WAR; see the [installation and deployment guide](SETUP.md), section 5.
