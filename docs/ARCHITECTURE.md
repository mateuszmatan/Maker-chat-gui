# Architecture and Request Flow

| | |
|---|---|
| **Document** | Architecture and request flow |
| **Application** | `maker-chat-gui` (AIden) |
| **Applies to** | Version 1.0.0 |
| **Last updated** | 17 December 2026 |

This document describes the components of AIden, the path one question takes through them, and how the Global Production Management (GPM) view presents that path for a single event. It is written from the code of this repository and of the KDB data service. The diagrams are kept in this document as source in Mermaid notation, so that they are drawn from the source by any tool that supports the notation. The documentation contains no image files.

## Contents

1. [Components](#components)
2. [Request flow](#request-flow)
3. [The short description and the implementation](#the-short-description-and-the-implementation)
4. [Timing](#timing)
5. [Other paths](#other-paths)
6. [The flow in the GPM view](#the-flow-in-the-gpm-view)
7. [Known limitations](#known-limitations)

## Components

```mermaid
%%{init: {"flowchart": {"wrappingWidth": 480}}}%%
flowchart LR
    users["Users<br/>business users, GPM, administrators"]
    browser["AIden GUI, browser<br/>Angular application<br/>tabs: Chat, GPM, Admin"]
    server["AIden GUI, server<br/>Spring Boot application, REST API under /api<br/>chat flow, prompt versions, metrics, event log,<br/>registry of backend services"]
    audit[("Audit database<br/>Oracle, owned by the GUI server")]
    entitlements["BBH entitlements<br/>single sign-on, AdminLite<br/>users, permissions, roles"]

    subgraph ailab["AI Lab"]
        proxy["AI Lab Proxy<br/>turns a question into SQL"]
        llm["LLM<br/>language model"]
    end

    subgraph backends["Backend services, registered in the Admin panel"]
        kdbService["KDB data service<br/>domain: Foreign Exchange"]
        kdb[("KDB")]
        oracleService["Oracle data service<br/>not registered yet"]
        oracle[("Oracle")]
        nextService["Next data service<br/>registered with Add service"]
        nextDatabase[("Its database")]
        idf["IDF<br/>domain: Fund Accounting<br/>prepared SPARQL queries, no LLM"]
    end

    users -- HTTPS --> browser
    browser -- "REST /api/**" --> server
    server -- "events, prompt versions, backend services" --> audit
    server -- permissions --> entitlements
    server -- "question + active system prompt" --> proxy
    proxy -- prompt --> llm
    server -- "SQL, POST /api/kdb/query" --> kdbService
    kdbService -- "q over IPC" --> kdb
    server -.-> oracleService
    oracleService -.-> oracle
    server -.-> nextService
    nextService -.-> nextDatabase
    server -- SPARQL --> idf

    classDef repository stroke-width: 3px
    classDef planned stroke-dasharray: 6 4
    class browser,server repository
    class oracleService,oracle,nextService,nextDatabase planned
```

The two components with the bold outline are built from this repository. A dashed outline marks a data service, with its database, that is not registered yet.

| Component | Responsibility | Location |
|---|---|---|
| AIden GUI, browser | Angular application with the Chat, GPM and Admin tabs. It sends one request per question and shows the answer. | `frontend/` |
| AIden GUI, server | Spring Boot application packaged as a WAR. It serves the Angular application and the REST API under `/api`, runs the chat flow, owns the domains, prompt versions, metrics and the event log, and reports the status of the services it calls. | `backend/` |
| Audit database | Oracle schema owned by the GUI server. It holds the event log, the domains with their state, the prompt versions per domain, the active version per domain, the registered backend services, the user profiles and the role mapping. Its structure is described by a Liquibase changelog. On a workstation, the profile `local` replaces it with an H2 database in memory that is filled with sample data. | BBH infrastructure |
| AI Lab Proxy and LLM | AI Lab turns a question and a system prompt into SQL. The GUI server calls the AI Lab endpoint; AI Lab calls the language model. | AI Lab |
| Data services | One service per database, registered in the Admin panel as a SQL data service of one or more domains. A data service receives SQL, runs it against its database and returns a data table. The KDB data service is in use. | separate repositories |
| IDF | SPARQL endpoint, registered in the Admin panel as an IDF service. It answers the prepared queries of the Fund Accounting domain and provides the dictionary of sensitive terms. | BBH infrastructure |
| BBH entitlements | The single sign-on supplies the identity of the user and the product permissions with the session. Users, their permissions and their roles are administered in AdminLite. | BBH infrastructure |

The GUI server selects the backend service by the domain of the question. Administrators register the services in the Admin panel with **Add service**: name, type, domain, REST endpoint address, health endpoint address and port. The registry is kept in the audit database, so a further database is connected without a change of the configuration, a restart or a change to the flow described below. Several services can serve one domain; they are asked in the order in which they were registered, and the next one is asked when a service does not respond.

The GUI server does not depend on AI Lab or on the backend services to start. It calls them when a question needs them, and a service that is not running affects only those questions, see [Other paths](#other-paths). The status of every service is shown in the Admin panel and, for services that are not responding, in the GPM view.

## Request flow

The diagram shows a question of a domain that is served by a SQL data service, from the business user to the answer on the screen.

```mermaid
sequenceDiagram
    autonumber
    actor User as Business user
    box AIden GUI (this repository)
        participant Browser as AIden GUI<br/>browser (Angular)
        participant Server as AIden GUI<br/>server (Spring Boot)
    end
    participant Audit as Audit database<br/>Oracle
    box AI Lab
        participant Proxy as AI Lab Proxy
        participant LLM
    end
    box Data backend
        participant Service as Data service<br/>registered for the domain
        participant Database as Database<br/>KDB today
    end

    User->>Browser: Question
    Browser->>Server: POST /api/chat
    Server->>Audit: Register event (REQUEST_TIMESTAMP)
    Note over Server: Select the active prompt version of the domain
    rect rgba(128, 128, 128, 0.12)
        Note over Server,LLM: AI Lab round trip
        Server->>Proxy: Question + active system prompt (REQUEST_TO_LLM_TIMESTAMP)
        Proxy->>LLM: Prompt
        LLM-->>Proxy: SQL
        Proxy-->>Server: SQL or rejection code
    end
    Server->>Audit: Store SQL (RESPONSE_FROM_LLM_TIMESTAMP)
    Note over Server: Check the SQL before execution
    rect rgba(128, 128, 128, 0.12)
        Note over Server,Database: Data service round trip
        Server->>Service: SQL with X-Request-Id (SQL_EXECUTION_TIMESTAMP)
        Service->>Database: Translated statement
        Database-->>Service: Rows
        Service-->>Server: Data table, durationMs, traceId (SQL_RESPONSE_TIMESTAMP)
    end
    Server->>Audit: Store answer (RESPONSE_TIMESTAMP)
    Server-->>Browser: Answer (ChatResponse)
    Browser-->>User: Result table
```

A solid arrow is a request and a dashed arrow is a response. A name in capitals is the timestamp that the GUI server takes at that step and records in `FCT_EVENT_LOG`. The two shaded parts are the round trips that are measured as one span each, see [Timing](#timing).

| Step | From | To | What happens |
|---|---|---|---|
| 1 | Business user | GUI, browser | The user selects a domain and asks a question. |
| 2 | GUI, browser | GUI, server | `POST /api/chat` with the question, the domain and, for a follow-up question, the chat group. |
| 3 | GUI, server | Audit database | The server registers the event with a request ID and records `REQUEST_TIMESTAMP`. It then reads the active prompt version of the domain and the user context, and stores the number of that version with the event. |
| 4 | GUI, server | AI Lab Proxy | The server sends the question and the system prompt of the version stored with the event. If the domain has no active prompt, the prompt built into the application is used. |
| 5 | AI Lab Proxy | LLM | AI Lab forwards the request to the language model. |
| 6 | LLM | AI Lab Proxy | The model answers with SQL or with a rejection code. |
| 7 | AI Lab Proxy | GUI, server | AI Lab returns the answer of the model. |
| 8 | GUI, server | Audit database | The server stores the answer of the model, records `RESPONSE_FROM_LLM_TIMESTAMP` and checks the SQL before execution: a `SELECT` statement, no data-modifying keyword, no unresolved placeholder, no construct the database does not support. |
| 9 | GUI, server | Data service | The server sends the SQL as plain text with the request ID in the `X-Request-Id` header to the first data service registered for the domain. When that service does not respond, steps 9 to 12 are repeated with the next one, and the event records the name of the service that answered. |
| 10 | Data service | Database | The data service translates the SQL into a statement of the database and runs it. |
| 11 | Database | Data service | The database returns the rows. |
| 12 | Data service | GUI, server | The data service returns the data table, the executed statements, its own duration (`durationMs`), the row count and the trace ID, which equals the request ID. |
| 13 | GUI, server | Audit database | The server stores the answer and records `RESPONSE_TIMESTAMP`, together with the timestamps taken at steps 4, 9 and 12. |
| 14 | GUI, server | GUI, browser | The server returns the answer: the data table, limited to the configured number of rows, and the SQL. |
| 15 | GUI, browser | Business user | The browser shows the result table, or the message when the request stopped earlier. |

## The short description and the implementation

The flow is often summarised as: business user, GUI, AI Lab Proxy, LLM, GUI, backend, KDB and back to the GUI. The implementation follows that order. It differs from the summary in the following points.

| Summary | Implementation |
|---|---|
| The GUI is one participant. | The GUI consists of the Angular application in the browser and the GUI server. The browser sends a single request and waits for the final answer. All calls to AI Lab and to the data service are made by the GUI server. |
| The answer of the LLM returns to the GUI before the backend is called. | It returns to the GUI server, not to the browser. The user sees the SQL only together with the final answer. |
| The GUI calls the AI Lab Proxy, which calls the LLM. | The GUI server makes one call to AI Lab. The call from the proxy to the model is internal to AI Lab; the GUI server cannot observe or time it separately. |
| The backend is called with the SQL. | Before the call the GUI server checks the SQL. SQL that fails the check is not sent, and the user receives the reason together with the SQL. |
| The backend is the KDB service. | The backend service is chosen by the domain of the question from the services registered in the Admin panel. Domains without a SQL data service do not use AI Lab at all: a domain with an IDF service, such as Fund Accounting, is answered from a prepared SPARQL query, and a domain without any registered service receives a message that no backend service is registered. |
| Not mentioned. | Every request is recorded in the audit database at steps 3, 8 and 13. These records are the source of the GPM view and of the metrics in the Admin panel. |
| Not mentioned. | The system prompt sent to AI Lab is the active prompt version of the domain, maintained in the Admin panel. Its number is stored with the event, and a version that an event refers to can no longer be changed or deleted. |

## Timing

The GUI server records six timestamps per event in `FCT_EVENT_LOG`. The time between two neighbouring timestamps is one measured span.

| Span | From | To | Covers | Counted to stage |
|---|---|---|---|---|
| Prepare | `REQUEST_TIMESTAMP` | `REQUEST_TO_LLM_TIMESTAMP` | Reading the active prompt version and the user context, storing the version number with the event (step 3) | AIden GUI |
| AI Lab round trip | `REQUEST_TO_LLM_TIMESTAMP` | `RESPONSE_FROM_LLM_TIMESTAMP` | Steps 4 to 7, including the connection to AI Lab, the proxy and the model | AI Lab |
| Store and check SQL | `RESPONSE_FROM_LLM_TIMESTAMP` | `SQL_EXECUTION_TIMESTAMP` | Step 8 | Data backend |
| Data service round trip | `SQL_EXECUTION_TIMESTAMP` | `SQL_RESPONSE_TIMESTAMP` | Steps 9 to 12, including the connection to the data service and the database call | Data backend |
| Store answer | `SQL_RESPONSE_TIMESTAMP` | `RESPONSE_TIMESTAMP` | Step 13 | AIden GUI |

The five spans add up to the total time of the event, `RESPONSE_TIMESTAMP` minus `REQUEST_TIMESTAMP`. The time of a stage in the GPM view is the sum of the spans counted to it.

Two further figures are derived from the answer of the data service:

- **Time in the data service.** The data service reports `durationMs`, measured from the arrival of the SQL to the completed answer. It covers the translation of the SQL, the database call and the mapping of the rows (steps 10 and 11).
- **Time on the connection.** The data service round trip minus `durationMs`. It covers the network and the serialisation between the GUI server and the data service in both directions.

The following is not measured:

- Steps 1, 2, 14 and 15. The audit clock starts when the GUI server registers the event and stops when it stores the answer. Network time between the browser and the server and rendering time in the browser are outside it.
- The share of the proxy and of the model in the AI Lab round trip. AI Lab does not return timing information.
- The share of the database in the time reported by the data service.

A span that ends in a failure has no closing timestamp of its own. It is then measured up to `RESPONSE_TIMESTAMP`, the moment the error message was stored.

## Other paths

| Outcome | Where the path stops | What the user receives | GPM view |
|---|---|---|---|
| The request cannot be prepared | Step 3 | A general error message with the event ID as reference | Stage AIden GUI failed |
| AI Lab is not responding: it cannot be reached, does not answer in time or answers with HTTP 408, 502, 503 or 504 | Step 7 | The message `AI Lab is not responding (<reason>).` | Stage AI Lab failed; steps 5 and 6 not known |
| AI Lab answers with another error | Step 7 | The reason by category: authorisation, rate limit, server error, or an answer without SQL | Stage AI Lab failed; steps 5 and 6 not known |
| The model rejects the question | Step 7 | The explanation that belongs to the rejection code: data modification, question out of scope or invalid date range | Stage AI Lab rejected |
| The SQL fails the check | Step 8 | The reason and the SQL | Data backend failed at step 8; steps 9 to 12 not reached |
| No data service of the domain responds: each cannot be reached, does not answer in time or answers with HTTP 502, 503 or 504 | Step 12 | The message `<name> is not responding (<reason>).` for every data service of the domain, and the SQL | Data backend, named after the last service asked, failed; steps 10 and 11 not known |
| A data service or its database reports an error | Step 12 | The error of the database or of the service, and the SQL. The next service is not asked. | Data backend failed; steps 10 and 11 not known |
| Domain served by IDF | No AI Lab call | The rows returned by the prepared SPARQL query, a message that no information is available, or the message `<name> is not responding (<reason>).` for every IDF service of the domain | Stages AIden GUI and the IDF service |
| Disabled domain | Step 3 | The message `This domain is disabled and takes no questions. Start a new chat in another domain.` | Stage AIden GUI failed at the step that finds the domain disabled |
| Domain without a registered service | Step 3 | The message `No backend service is registered for this domain. An administrator can add one in the Admin panel under Services.` | Stage AIden GUI failed at the lookup of a backend service |

In every case the path ends with steps 13 to 15: the message is stored in the audit database and returned to the browser. The AI Lab call and the data service call each time out after 120 seconds by default (`api.ai-lab.timeoutSeconds`, `api.data-service-timeout`).

## The flow in the GPM view

The GPM tab lists the events of the audit log. **Show details** opens one event with its processing stages and its communication path.

- **Processing stages** summarise the event in up to three stages, AIden GUI, AI Lab and the data backend, which carries the name of the backend service that answered or was asked last, each with its result and its time.
- **Communication path** lists every step of the [request flow](#request-flow) in the order it travelled, drawn between the participants of the request. A bracket in the time column joins the steps that were measured together and carries their time. A time reported by the data service is shown next to its step.
- **Details.** Pointing at a stage or at a step, or selecting it with the keyboard, shows what it received and returned: the prompt and the metadata of the request, the generated SQL, the statement run by the data service, the data table, the error and the trace ID. The stage that stopped the request is selected when the event is opened.

The list itself shows the reason of every failed event, and a notice above it names the services that are not responding at that moment, each with the reason and the time of its last response. A production manager therefore sees that a service is not running without opening an event. The notice is served by `GET /api/gpm/services`, described in the [API reference](API.md), section 8.

A step has one of five results:

| Result | Meaning |
|---|---|
| Success | The step completed. |
| Failed | The step ended with an error. The error is shown with the step. |
| Rejected | The question was refused, by the model or because the domain cannot answer it. |
| Not reached | The request stopped before this step. |
| Not known | The step lies inside a called service whose call failed, so the GUI server cannot tell whether it took place. The log of the called service records it under the trace ID of the request. |

The view is served by `GET /api/gpm/events/{eventId}`, described in the [API reference](API.md), section 7.2. The answer contains the stages, the participants and the path, so other tools can use the same data.

## Known limitations

- The user and domain context that step 3 reads is kept in the memory of one server instance and is filled by `GET /api/user/info`. A question that reaches an instance which has not served that call for the user ends with the general error message. Deployments with several instances need session affinity.
- The timestamps of steps 4, 9 and 12 are taken when the call is made and written to the audit database when the request ends. An event that is still in progress, or that ended without an answer, is shown with the step that did not complete and the note that no answer has been recorded.
- The split of the AI Lab round trip into proxy and model time, and the split of the data service time into service and database time, need timing information from those services. No change to the audit schema is required for the second: the answer of the data service is stored with the event.
