# API Reference

| | |
|---|---|
| **Document** | API reference |
| **Application** | `maker-chat-gui` (AIden) |
| **Applies to** | Version 1.0.0 |
| **Last updated** | 17 December 2026 |

## 1. Overview

The application server of AIden offers one REST API under `/api`. The Angular application is its only intended client. The API has three parts: the chat functions, the Admin panel and the GPM view.

| Item | Value |
|---|---|
| Base path | `/api` |
| Default port | `8080` |
| Authentication | Session of the BBH single sign-on. Every request requires an authenticated session. |
| Authorisation | By permission of the user, see section 2.2 |
| Format | JSON (`application/json`), unless stated otherwise |
| Machine-readable description | OpenAPI 3.1, see section 11 |

### 1.1 Operations

| Method | Path | Purpose | Access |
|---|---|---|---|
| `GET` | `/api/user/info` | Name and domains of the signed-in user | Every user |
| `GET` | `/api/access` | Areas the signed-in user may open | Every user |
| `POST` | `/api/chat` | Ask a question | Every user |
| `GET` | `/api/chat-history/all` | Conversations of the signed-in user | Every user |
| `GET` | `/api/chat-history/meta-data/{groupId}` | One conversation without its events | Every user |
| `GET` | `/api/chat-history/detailed/{groupId}` | One conversation with its events | Every user |
| `GET` | `/api/export/csv/{eventId}` | Result of an event as CSV | Every user |
| `GET` | `/api/export/xlsx/{eventId}` | Result of an event as Excel workbook | Every user |
| `GET` | `/api/feedback/reasons` | Reasons for negative feedback | Every user |
| `POST` | `/api/feedback` | Rate an answer | Every user |
| `GET` | `/api/admin/domains` | Domains with their state, active prompt version, backend services and last prompt | Administrator |
| `POST` | `/api/admin/domains` | Add a domain | Administrator |
| `PUT` | `/api/admin/domains/{id}` | Rename, disable or enable a domain | Administrator |
| `DELETE` | `/api/admin/domains/{id}` | Delete a domain without prompts | Administrator |
| `GET` | `/api/admin/domains/{domainId}/prompts` | Prompt versions of a domain | Administrator |
| `POST` | `/api/admin/domains/{domainId}/prompts` | Add a prompt as a new version | Administrator |
| `PUT` | `/api/admin/prompts/{id}` | Edit a prompt version | Administrator |
| `PUT` | `/api/admin/prompts/{id}/active` | Make a version the active one | Administrator |
| `DELETE` | `/api/admin/prompts/{id}` | Delete a version that is not active | Administrator |
| `GET` | `/api/admin/metrics` | Usage metrics | Administrator |
| `GET` | `/api/admin/services` | Status of the services | Administrator |
| `GET` | `/api/admin/backend-services` | Registered backend services | Administrator |
| `POST` | `/api/admin/backend-services` | Register a backend service | Administrator |
| `PUT` | `/api/admin/backend-services/{id}` | Change a backend service | Administrator |
| `DELETE` | `/api/admin/backend-services/{id}` | Remove a backend service | Administrator |
| `GET` | `/api/gpm/events` | Event list | GPM |
| `GET` | `/api/gpm/events/{eventId}` | Stages and communication path of an event | GPM |
| `GET` | `/api/gpm/services` | Status of the services | GPM |

Two further operations support the platform and are not used by the Angular application: `GET /api/apigee/user/permissions` and `GET /api/apigee/user/products` forward a query to the BBH entitlement API, and `GET /api/refreshSensitiveData` reads the dictionary of sensitive terms again.

## 2. Conventions

### 2.1 Session and CSRF protection

Requests without an authenticated session are handled by the BBH single sign-on and do not reach the API. Requests with the methods `POST`, `PUT` and `DELETE` must carry the CSRF token: the server sets the cookie `XSRF-TOKEN`, and the client returns its value in the header `X-XSRF-TOKEN`. A request without the token is answered with HTTP 403.

### 2.2 Permissions

| Access | Rule |
|---|---|
| Every user | An authenticated session |
| GPM | The session of the user carries the GPM permission or the admin permission |
| Administrator | The session of the user carries the admin permission |

The permissions of a user are the product permissions that the BBH single sign-on supplies with the session. Users, their permissions and their roles are administered in AdminLite; the API has no operations for them. The names of the two permissions are configured, see the [backend guide](BACKEND.md), section 6.

A request that breaks a rule is answered with HTTP 403 and a problem document:

```json
{
  "type": "about:blank",
  "title": "Forbidden",
  "status": 403,
  "detail": "User A100002 has no access to /api/admin/metrics",
  "instance": "/api/admin/metrics"
}
```

### 2.3 Dates and times

Timestamps are local date-times in ISO 8601 notation without a zone, for example `2026-12-11T20:02:16.785574`. They are expressed in the time zone of the application server. Date parameters are ISO dates, for example `2026-12-01`.

### 2.4 Errors

| Operations | Form of an error |
|---|---|
| Admin panel and GPM view | Problem document according to RFC 9457, media type `application/problem+json`, with the fields `type`, `title`, `status`, `detail` and `instance` |
| Chat | HTTP 200. The field `message` of the answer states why no result table was produced, see section 4.1. |
| Feedback | Plain text |
| Other failures | Standard error body of the framework with `timestamp`, `status`, `error` and `path` |

## 3. Session

### 3.1 User information

`GET /api/user/info`

Returns the name of the signed-in user, as supplied by the single sign-on and in upper case, and the domains the user may ask questions about. These are the enabled domains of the domain registry, in the order of their identifiers and with the names stored there; a disabled domain is not listed, see section 10. The call also prepares the domain context of the user on the server; the Angular application makes it once at start-up, before the first question.

```json
{
  "name": "A100001",
  "domains": [
    { "id": 2, "name": "Foreign Exchange" },
    { "id": 3, "name": "Fund Accounting Central Pricing" }
  ]
}
```

| Status | Meaning |
|---|---|
| `200 OK` | User information |
| `404 Not Found` | The session carries no user; the body is a text message |
| `500 Internal Server Error` | The user information could not be read; the body is a text message |

### 3.2 Access

`GET /api/access`

```json
{ "lanId": "A100001", "admin": false, "gpm": true }
```

| Field | Description |
|---|---|
| `lanId` | LAN ID of the signed-in user |
| `admin` | The user may open the Admin panel |
| `gpm` | The user may open the GPM view |

## 4. Chat

### 4.1 Ask a question

`POST /api/chat`

| Field of the request | Type | Required | Description |
|---|---|---|---|
| `question` | string | yes | The question in plain language |
| `domainId` | integer | yes | Domain of the question, from `/api/user/info` |
| `groupId` | integer | no | Conversation the question belongs to. Without it a new conversation is opened. |

```json
{ "question": "Show me the total FX volume by currency pair since January 2026", "domainId": 2 }
```

The answer has the same structure for every outcome.

| Field | Type | Description |
|---|---|---|
| `dataTable` | object or `null` | The result, `null` when no result table was produced |
| `dataTable.dataTableDetails.eventId` | integer | Event the result belongs to |
| `dataTable.dataTableDetails.headers` | array of strings | Column names in the order of the result |
| `dataTable.dataTableDetails.rows` | array of objects | Rows; the keys are the column names, the values are text |
| `dataTable.totalCount` | integer | Number of rows of the complete result |
| `dataTable.actualCount` | integer | Number of rows in this answer, at most 50 |
| `message` | string or `null` | Reason why no result table was produced |
| `groupId` | integer | Conversation of the question |
| `eventId` | integer | Event of the question; the key for export, feedback and the GPM view |
| `sql` | string or `null` | The generated SQL. It is also returned when its execution failed. |
| `kdbSql` | string or `null` | The statement the data service sent to its database |

Answer with a result table:

```json
{
  "dataTable": {
    "dataTableDetails": {
      "eventId": 67,
      "headers": ["currency_pair", "volume_usd", "trades"],
      "rows": [
        { "currency_pair": "EUR/USD", "volume_usd": "1284500000", "trades": "412" },
        { "currency_pair": "USD/JPY", "volume_usd": "902300000", "trades": "301" }
      ]
    },
    "totalCount": 2,
    "actualCount": 2
  },
  "message": null,
  "groupId": 67,
  "eventId": 67,
  "sql": "SELECT currency_pair, SUM(notional_usd) AS volume_usd, COUNT(*) AS trades FROM fx_trades WHERE trade_date >= '2026-01-01' GROUP BY currency_pair ORDER BY volume_usd DESC",
  "kdbSql": "select volume_usd:sum notional_usd, trades:count i by currency_pair from fx_trades where trade_date>=2026.01.01"
}
```

Answer when the database rejected the statement:

```json
{
  "dataTable": null,
  "message": "Error occurred during execution in KDB: kdb error: settlement_desk (unknown column)",
  "groupId": 67,
  "eventId": 68,
  "sql": "SELECT settlement_desk FROM fx_trades WHERE trade_date >= '2026-01-01'",
  "kdbSql": null
}
```

Answer when the data service is not running:

```json
{
  "dataTable": null,
  "message": "KDB service is not responding (Connection refused).",
  "groupId": 67,
  "eventId": 69,
  "sql": "SELECT currency_pair, SUM(notional_usd) AS volume_usd FROM fx_trades WHERE trade_date >= '2026-01-01' GROUP BY currency_pair",
  "kdbSql": null
}
```

| Outcome | `message` | `sql` |
|---|---|---|
| Result table | `null` | set |
| The model rejects the question | `REJECT: ...` with the explanation of the rejection | `null` |
| AI Lab is not responding | `AI Lab is not responding (<reason>).` | `null` |
| AI Lab answers with an error | `Error occurred while generating the SQL query: <reason>` | `null` |
| The SQL fails the check before execution | `The generated SQL was not sent to KDB. <reason>` | set |
| No data service of the domain responds | `<name> is not responding (<reason>).` for every data service of the domain, in the order in which they were asked, with the registered name as `<name>` | set |
| A data service or its database reports an error | `Error occurred during execution in KDB: <reason>` | set |
| No IDF service of the domain responds | `<name> is not responding (<reason>).` for every IDF service of the domain | `null` |
| No backend service is registered for the domain | `No backend service is registered for this domain. An administrator can add one in the Admin panel under Services.` | `null` |
| The domain is disabled | `This domain is disabled and takes no questions. Start a new chat in another domain.` | `null` |
| No information for the question | `Sorry, I don’t have any information on that topic right now.` | `null` |
| The request cannot be prepared | `Sorry, it looks like something went wrong during answer generation. (reference: Event ID <id>)` | `null` |

A service is not responding when it cannot be reached, does not answer within its time limit or answers with HTTP 502, 503 or 504. The next registered service of the same type and domain is then asked, see section 9. The reason names the cause, for example `Connection refused`, `Unknown host`, `no answer within 120 seconds` or `HTTP 503`. The same message is stored with the event and returned by the event list of section 7.1 as `failure`.

| Status | Meaning |
|---|---|
| `200 OK` | The question was registered as an event. The outcome is in the body. |
| `403 Forbidden` | The CSRF token is missing |
| `500 Internal Server Error` | The question is empty. No event is registered. |

### 4.2 Conversations

`GET /api/chat-history/all`

Returns the conversations of the signed-in user as a page. Parameters: `page` (from 0), `size` (default 10) and `sort` (default `updatedTimestamp,desc`).

| Field | Description |
|---|---|
| `content[].groupId` | Identifier of the conversation |
| `content[].domainId` | Domain of the conversation |
| `content[].userId` | Internal identifier of the user |
| `content[].groupName` | Name of the conversation, taken from its first question |
| `content[].createdTimestamp` | Start of the conversation |
| `totalElements`, `totalPages`, `number`, `size`, `first`, `last` | Position of the page |

`GET /api/chat-history/meta-data/{groupId}` returns one conversation with the fields above, `updatedTimestamp` and an empty list `chatGroupEvents`.

`GET /api/chat-history/detailed/{groupId}` returns the conversation with its events:

| Field of `chatGroupEvents[]` | Description |
|---|---|
| `eventId`, `requestId`, `sessionId`, `userId` | Identifiers of the event |
| `requestMessage` | The question |
| `responseMessage` | The message of the answer, `null` for a result table |
| `responseDataTable` | The result in the form of `dataTable` in section 4.1, `null` for a message |
| `executedSql`, `executedKdbSql` | The generated SQL and the statement sent to the database |
| `requestTimestamp`, `responseTimestamp` | Start and end of the request |

An unknown `groupId` is answered with HTTP 200 and an empty body.

### 4.3 Export

`GET /api/export/csv/{eventId}` and `GET /api/export/xlsx/{eventId}`

Return all rows of the result of an event as a file. The optional parameter `filenameBase` sets the first part of the file name; the server appends the date and time.

| Format | `Content-Type` | Example of `Content-Disposition` |
|---|---|---|
| CSV | `text/csv` | `attachment; filename="fxvolume-20261211-200246.csv"` |
| Excel | `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet` | `attachment; filename="export-20261211-200247.xlsx"` |

In the Excel workbook, text that represents a number or a date is written as a numeric or date cell. An event without a result table, and an unknown event, are answered with HTTP 500.

### 4.4 Feedback

`GET /api/feedback/reasons` returns the reasons a user can select for negative feedback, each with `reasonId` and `reasonName`.

`POST /api/feedback`

| Field of the request | Type | Required | Description |
|---|---|---|---|
| `eventId` | integer | yes | Event whose answer is rated |
| `isPositive` | boolean | yes | `true` for a positive rating |
| `issueReasonId` | integer | for a negative rating | Reason from `/api/feedback/reasons` |
| `comment` | string | no | Free text |

| Status | Body | Meaning |
|---|---|---|
| `200 OK` | `Thanks for your feedback!` | The rating was stored |
| `409 Conflict` | `Feedback already submitted for this answer.` | The answer has been rated before |
| `500 Internal Server Error` | Standard error body | A negative rating without a reason |

## 5. Admin panel: prompts

A domain has any number of prompt versions and exactly one active version. Every request to AI Lab carries the active version of the domain of the question, and the event of the request stores the number of that version. A version that an event refers to is a used version. It keeps its text: it can be neither changed nor deleted.

The domains are listed by `GET /api/admin/domains`, see section 10. The prompt versions of a disabled domain can be read and changed like those of an enabled one.

### 5.1 Types

`PromptVersion`

| Field | Description |
|---|---|
| `id` | Identifier of the version, used in the paths below |
| `domainId` | Domain of the version |
| `version` | Version number within the domain, starting at 1 |
| `prompt` | The system prompt. `null` when no text is stored for the version; a request then carries the prompt built into the application. |
| `active` | `true` for the active version of the domain |
| `used` | `true` when at least one event refers to the version |
| `createdBy`, `createdTimestamp` | Author and time of creation |
| `updatedBy`, `updatedTimestamp` | Author and time of the last change |

`PromptRequest`

| Field | Type | Required | Description |
|---|---|---|---|
| `prompt` | string | yes, not blank | The system prompt |
| `activate` | boolean | no, default `false` | Make this version the active one in the same step |

### 5.2 Operations

| Operation | Request body | Response | Notes |
|---|---|---|---|
| `GET /api/admin/domains/{domainId}/prompts` | | `PromptVersion[]`, newest first | |
| `POST /api/admin/domains/{domainId}/prompts` | `PromptRequest` | `PromptVersion` | The new version receives the next version number of the domain. A number that events refer to is never assigned again. |
| `PUT /api/admin/prompts/{id}` | `PromptRequest` | `PromptVersion` | Replaces the text of a version that is not used. To change the text of a used version, add a new version. |
| `PUT /api/admin/prompts/{id}/active` | | `PromptVersion` | The previously active version of the domain becomes inactive. Allowed for used and unused versions. |
| `DELETE /api/admin/prompts/{id}` | | empty | Not allowed for a used version and for the active version |

```bash
curl -X POST https://<host>/api/admin/domains/2/prompts \
  -H 'Content-Type: application/json' -H 'X-XSRF-TOKEN: <token>' --cookie '<session cookies>' \
  -d '{"prompt": "You are an ANSI SQL generator for the FX volume dataset. Answer with a single SELECT statement and always filter by a date range.", "activate": true}'
```

```json
{
  "id": 5,
  "domainId": 2,
  "version": 4,
  "prompt": "You are an ANSI SQL generator for the FX volume dataset. Answer with a single SELECT statement and always filter by a date range.",
  "active": true,
  "used": false,
  "createdBy": "A100001",
  "createdTimestamp": "2026-12-11T21:34:23.064279",
  "updatedBy": null,
  "updatedTimestamp": "2026-12-11T21:34:23.064299"
}
```

| Status | `detail` | Meaning |
|---|---|---|
| `400 Bad Request` | `prompt must not be blank` | The prompt is missing or blank |
| `404 Not Found` | `Domain <id> not found`, `Prompt version <id> not found` | Unknown domain or version |
| `409 Conflict` | `Prompt version <number> has been used by requests and cannot be changed. Save the text as a new version instead.` | Attempt to edit a used version |
| `409 Conflict` | `Prompt version <number> has been used by requests and cannot be deleted.` | Attempt to delete a used version |
| `409 Conflict` | `The active prompt cannot be deleted. Activate another version first.` | Attempt to delete the active version that is not used |

## 6. Admin panel: metrics

`GET /api/admin/metrics`

| Parameter | Type | Default | Description |
|---|---|---|---|
| `from` | ISO date | 30 days before `to` | First day of the period |
| `to` | ISO date | today | Last day of the period |

`Metrics`

| Field | Description |
|---|---|
| `total` | One `Bucket` for the whole period |
| `perDay` | One `Bucket` per day; the key is the date |
| `perUser` | One `Bucket` per user; the key is the LAN ID |
| `perDomain` | One `Bucket` per domain; the key is the identifier of the domain |
| `p95AiMs` | 95th percentile of the AI Lab round trip, in milliseconds |
| `p95BackendMs` | 95th percentile of the data service round trip, in milliseconds |

`Bucket`

| Field | Description |
|---|---|
| `key` | Day, LAN ID, domain or `total` |
| `prompts` | Number of requests |
| `failures` | Number of failed requests |
| `failurePct` | Failed requests in percent of all requests, with one decimal place |
| `p95Ms` | 95th percentile of the total time of a request, in milliseconds |

A request counts as failed when it did not end with a result table. Requests of an unknown user or without a domain are grouped under the key `unknown`.

```json
{
  "total": { "key": "total", "prompts": 72, "failures": 24, "failurePct": 33.3, "p95Ms": 3635 },
  "perDay": [ { "key": "2026-11-28", "prompts": 4, "failures": 1, "failurePct": 25.0, "p95Ms": 2339 } ],
  "perUser": [ { "key": "A100001", "prompts": 17, "failures": 5, "failurePct": 29.4, "p95Ms": 4048 } ],
  "perDomain": [ { "key": "2", "prompts": 59, "failures": 18, "failurePct": 30.5, "p95Ms": 3812 } ],
  "p95AiMs": 3035,
  "p95BackendMs": 959
}
```

A parameter that is not a date is answered with HTTP 400 and the detail `Failed to convert 'from' with value: '<value>'`.

## 7. GPM view

### 7.1 Event list

`GET /api/gpm/events`

| Parameter | Type | Default | Description |
|---|---|---|---|
| `lanId` | string | | Events of users whose LAN ID contains the text; case is ignored |
| `prompt` | string | | Events whose question contains the text; case is ignored |
| `from` | ISO date | 30 days before `to` | First day of the period |
| `to` | ISO date | today | Last day of the period |
| `failedOnly` | boolean | `false` | Only events that did not end with a result table |
| `page` | integer | `0` | Page, counted from 0 |
| `size` | integer | `25` | Events per page, from 1 to 200 |
| `sort` | string | `requestTimestamp` | `requestTimestamp`, `lanId`, `promptStart`, `domainId`, `durationMs` or `eventId` |
| `descending` | boolean | `true` | Direction of the sorting |

The response has the fields `content`, an array of `EventRow`, and `totalElements`, the number of events that match the filter.

`EventRow`

| Field | Description |
|---|---|
| `eventId` | Identifier of the event |
| `lanId` | LAN ID of the user |
| `requestTimestamp` | Date and time of execution |
| `promptStart` | First 30 characters of the question |
| `domainId` | Domain of the question |
| `failed` | `true` when the request did not end with a result table |
| `durationMs` | Total time of the request in milliseconds, `null` while no answer is recorded |
| `failure` | The first 200 characters of the message with which a failed request ended. `null` for a request that ended with a result table and while no answer is recorded. |

```json
{
  "content": [
    {
      "eventId": 3,
      "lanId": "A100003",
      "requestTimestamp": "2026-12-11T10:00:04.81055",
      "promptStart": "FX volume for EUR/USD in 2026 ",
      "domainId": 2,
      "failed": true,
      "durationMs": 1227,
      "failure": "KDB service is not responding (Connection refused)."
    }
  ],
  "totalElements": 3
}
```

### 7.2 Event details

`GET /api/gpm/events/{eventId}`

Returns one event with its processing stages and its communication path. The path lists every message of the request in the order it travelled. Its meaning and the origin of every time are described in [Architecture and request flow](ARCHITECTURE.md).

| Field | Description |
|---|---|
| `event` | The event as `EventRow` |
| `stages` | The stages of the pipeline, in order |
| `participants` | The components that take part in the path of this event, in order |
| `path` | The steps of the path, in order |

`Stage`

| Field | Description |
|---|---|
| `key` | `gui`, `ai` or `backend` |
| `name` | Display name: `AIden GUI`, `AI Lab`, and for the third stage the name of the backend service that answered the question or was asked last. Events recorded before the service registry show the names of the data services of the domain, or `IDF`. |
| `status` | Result of the stage: `FAILED` or `REJECTED` when one of its steps ended so, `SKIPPED` when none of its steps was reached, `SUCCESS` otherwise |
| `startedAt` | Earliest time recorded for a step of the stage |
| `durationMs` | Sum of the times measured by the application server for the steps of the stage |
| `error` | Message of the failure, `null` otherwise |
| `details` | What the stage received and returned, see the details below |

`Participant`

| Field | Description |
|---|---|
| `key` | `user`, `browser`, `server`, `aiProxy`, `llm`, `dataService`, `database` or `idf` |
| `name` | Display name. For `dataService`, `database` and `idf`: the name of the backend service, as for the third stage. |
| `role` | Role of the component where two share a name, for example `browser` and `server` |

`Hop`, one step of the path

| Field | Description |
|---|---|
| `step` | Number of the step, from 1 |
| `stage` | Stage the step belongs to |
| `from`, `to` | Keys of the sending and the receiving participant. A step inside the application server has the same value in both. |
| `label` | What happens in the step |
| `status` | Result of the step |
| `at` | Time at which the step was recorded, `null` when the audit log holds none |
| `durationMs` | Measured time of the span that ends with this step, `null` when the step is not measured |
| `timedFromStep` | Number of the step at which that span starts |
| `reported` | `true` when the time was reported by the data service instead of measured by the application server |
| `note` | Explanation for a step without a time of its own |
| `error` | Message of the failure, `null` otherwise |
| `details` | What the step carried |

Status values

| Value | Meaning |
|---|---|
| `SUCCESS` | Completed |
| `FAILED` | Ended with an error |
| `REJECTED` | The question was rejected: by the model, or because no information is available |
| `SKIPPED` | Not reached, because the request stopped earlier |
| `UNKNOWN` | The outcome is not visible from the application server |

Keys of `details`

| Key | Content | Appears at |
|---|---|---|
| `prompt` | The question | AIden GUI, AI Lab |
| `metadata` | `eventId`, `requestId`, `sessionId`, `lanId`, `domainId`, `chatGroupId`, `promptVersion` | AIden GUI |
| `sql` | The generated SQL | AI Lab, data service |
| `answer` | The message returned instead of a table | The stage or step that ended the request |
| `traceId` | Trace identifier of the data service; equals `requestId` | Data service |
| `executedKdbSql` | The statement sent to the database | Data service |
| `columns`, `rows`, `totalRows` | The returned data table, cut to its first 50 rows, and the number of all rows | Data service |
| `serviceDurationMs` | Time reported by the data service | Data service |
| `connectionMs` | Round trip to the data service minus `serviceDurationMs` | Data service |
| `raw` | The stored answer when it could not be read as a table | Data service |

Example of the step that reports a database error:

```json
{
  "step": 12,
  "stage": "backend",
  "from": "dataService",
  "to": "server",
  "label": "Returns the data table",
  "status": "FAILED",
  "at": "2026-12-11T10:07:36.757946",
  "durationMs": 212,
  "timedFromStep": 9,
  "reported": false,
  "note": null,
  "error": "Error occurred during execution in KDB: kdb error: settlement_desk (unknown column)",
  "details": {}
}
```

An unknown event is answered with HTTP 404 and the detail `Event <id> not found`.

## 8. Status of the services

`GET /api/admin/services` and `GET /api/gpm/services`

Both operations return the same list: one `ServiceStatus` for every registered backend service, in the order of section 9.2, then one each for AI Lab, the audit database and the dictionary of sensitive terms. The first operation serves the section Services of the Admin panel, the second the notice of the GPM view; they differ only in the permission they require.

The services are asked when the list is requested. A result is reused for five seconds, so frequent requests do not multiply the calls to the services. A service is up when it answers with an HTTP status below 500 within five seconds. Both values are configurable, see the [installation and deployment guide](SETUP.md), section 8.1.

`ServiceStatus`

| Field | Description |
|---|---|
| `key` | Stable identifier of the row: `service:<id>` for a backend service, `ai-lab`, `database` or `dlp-dictionary` |
| `name` | Display name: the registered name of a backend service, `AI Lab`, `Audit database` or `DLP dictionary` |
| `address` | Address that was asked: the health endpoint of a backend service, the address of AI Lab; `null` for the audit database and for the dictionary |
| `up` | `true` when the service answered the check |
| `checkedAt` | Time of the check |
| `lastResponse` | Time of the last check the service answered since the application server started, `null` when it has not answered yet. For the dictionary: the time it was last loaded. |
| `responseMs` | Time the answer took in milliseconds, `null` when the service did not answer and for the dictionary |
| `detail` | For a service that answered: the HTTP status, the product and version of the database, or the number of entries of the dictionary. Otherwise the reason, for example `Connection refused`, `No answer within 5 seconds` or `HTTP 503`. |
| `serviceId` | Identifier of the backend service of section 9, `null` for the other rows |

```json
[
  {
    "key": "service:1",
    "name": "KDB service",
    "address": "http://<host>:8082/actuator/health",
    "up": true,
    "checkedAt": "2026-12-15T10:42:07.118204",
    "lastResponse": "2026-12-15T10:42:07.118204",
    "responseMs": 12,
    "detail": "HTTP 200",
    "serviceId": 1
  },
  {
    "key": "service:3",
    "name": "IDF service",
    "address": "http://<host>:8089/actuator/health",
    "up": false,
    "checkedAt": "2026-12-15T10:42:07.121530",
    "lastResponse": "2026-12-15T09:15:41.002817",
    "responseMs": null,
    "detail": "Connection refused",
    "serviceId": 3
  },
  {
    "key": "database",
    "name": "Audit database",
    "address": null,
    "up": true,
    "checkedAt": "2026-12-15T10:42:07.109915",
    "lastResponse": "2026-12-15T10:42:07.109915",
    "responseMs": 3,
    "detail": "H2 2.4",
    "serviceId": null
  }
]
```

The example shows three rows of a run with the profile `local` while IDF is not running. The operations answer with HTTP 200 also when a service is not responding: the failure is reported in the row of the service and not as an error of the operation.

## 9. Admin panel: backend services

The backend services answer the questions of the domains. They are registered at run time and stored in the audit database; the configuration files hold no addresses of backend services. Rules for the fields and the order in which several services of a domain are asked are described in the [installation and deployment guide](SETUP.md), section 4.3.

### 9.1 Types

`BackendServiceRequest`

| Field | Type | Required | Description |
|---|---|---|---|
| `name` | string | yes, not blank, at most 100 characters | Unique name. Leading and trailing spaces are removed; names are compared without regard to case. |
| `type` | string | yes | `SQL` for a data service that runs generated SQL, `IDF` for an IDF service |
| `domainId` | integer | yes | Domain whose questions the service answers |
| `endpointUrl` | string | yes, at most 500 characters | Address of the query operation, `http://` or `https://`, without user name, password or fragment |
| `healthUrl` | string | yes, at most 500 characters | A path such as `/actuator/health`, or a complete address |
| `port` | integer | yes, 1 to 65535 | Port of the service |

`BackendService`

| Field | Description |
|---|---|
| `id` | Identifier, used in the paths below |
| `name`, `type`, `domainId`, `endpointUrl`, `healthUrl`, `port` | As registered |
| `domainName` | Display name of the domain |
| `endpoint` | Address that receives the queries: `endpointUrl` with `port` |
| `health` | Address of the status check: a path resolved against the host and port of the service, or the complete address, which receives `port` when it names none |
| `createdBy`, `createdTimestamp` | LAN ID of the administrator who registered the service, and the time |
| `updatedBy`, `updatedTimestamp` | LAN ID and time of the last change, `null` before the first change |

### 9.2 Operations

| Operation | Request body | Response | Notes |
|---|---|---|---|
| `GET /api/admin/backend-services` | | `BackendService[]` | Ordered by domain and, within a domain, by the order in which the services were registered. This is the order in which they are asked. |
| `POST /api/admin/backend-services` | `BackendServiceRequest` | `201 Created`, `BackendService` | The service is asked from the next question on, after the services already registered for its domain and type |
| `PUT /api/admin/backend-services/{id}` | `BackendServiceRequest` | `BackendService` | The service keeps its place in the order |
| `DELETE /api/admin/backend-services/{id}` | | empty | Events keep the name of the service that answered them |

```bash
curl -X POST https://<host>/api/admin/backend-services \
  -H 'Content-Type: application/json' -H 'X-XSRF-TOKEN: <token>' --cookie '<session cookies>' \
  -d '{"name": "KDB service", "type": "SQL", "domainId": 2, "endpointUrl": "http://<kdb host>/api/kdb/query", "healthUrl": "/actuator/health", "port": 8082}'
```

```json
{
  "id": 1,
  "name": "KDB service",
  "type": "SQL",
  "domainId": 2,
  "domainName": "Foreign Exchange",
  "endpointUrl": "http://<kdb host>/api/kdb/query",
  "healthUrl": "/actuator/health",
  "port": 8082,
  "endpoint": "http://<kdb host>:8082/api/kdb/query",
  "health": "http://<kdb host>:8082/actuator/health",
  "createdBy": "A100001",
  "createdTimestamp": "2026-12-16T09:12:44.501877",
  "updatedBy": null,
  "updatedTimestamp": null
}
```

| Status | `detail` | Meaning |
|---|---|---|
| `400 Bad Request` | `name must not be blank`, `port must be less than or equal to 65535` and similar | A field is missing or out of range. Several violations are joined with `; `. |
| `400 Bad Request` | `Domain <id> is not registered.` | Unknown domain |
| `400 Bad Request` | `The REST endpoint address must start with http:// or https://.` and the other rules of section 9.1 | The REST endpoint address is not valid |
| `400 Bad Request` | `The REST endpoint address names port <a>, but the port is <b>. Remove the port from the address or enter the same port.` | The address and the field `port` disagree |
| `400 Bad Request` | `The health endpoint address ..., or it must be a path such as /actuator/health.` | The health endpoint address is neither a path nor a valid address |
| `404 Not Found` | `Service <id> not found` | Unknown service |
| `409 Conflict` | `A service named <name> is already registered.` | The name is taken |

## 10. Admin panel: domains

A domain groups the questions of one business area. It has its own prompt versions and its own backend services. The domains are stored in the audit database and administered at run time.

An enabled domain is offered in the chat. A disabled domain is not offered and takes no questions: a question sent to it is answered with the message of section 4.1 and stored as an event. The prompt versions, the backend services and the events of a disabled domain are kept, and the domain remains visible in the Admin panel and in the GPM view. Every domain can be disabled and enabled again.

A domain can be deleted only while it has neither prompt versions nor prompts from users. The backend services registered for it are removed with it. A domain with prompts can only be disabled.

### 10.1 Types

`DomainRequest`

| Field | Type | Required | Description |
|---|---|---|---|
| `name` | string | yes, not blank, at most 255 characters | Display name, unique. Leading and trailing spaces are removed; names are compared without regard to case. |
| `enabled` | boolean | no | `false` disables the domain, `true` enables it. Without the field a new domain is enabled and an existing domain keeps its state. |

`DomainInfo`

| Field | Description |
|---|---|
| `id` | Identifier of the domain, assigned by the database |
| `name` | Display name |
| `activeVersion` | Number of the active prompt version, `null` when the domain has no prompt version |
| `backend` | Names of the backend services registered for the domain, separated by commas in the order in which they are asked; `null` when the domain has none |
| `enabled` | `true` when the domain is offered in the chat |
| `promptVersions` | Number of prompt versions of the domain |
| `prompts` | Number of questions that users asked in the domain |
| `lastPrompt` | Time of the last question in the domain, `null` when none was asked |
| `deletable` | `true` when the domain has neither prompt versions nor prompts from users |
| `createdBy`, `createdTimestamp` | LAN ID of the administrator who added the domain, and the time |
| `updatedBy`, `updatedTimestamp` | LAN ID and time of the last change, `null` before the first change |

### 10.2 Operations

| Operation | Request body | Response | Notes |
|---|---|---|---|
| `GET /api/admin/domains` | | `DomainInfo[]` | Enabled and disabled domains, ordered by identifier |
| `POST /api/admin/domains` | `DomainRequest` | `201 Created`, `DomainInfo` | An enabled domain is offered in the chat the next time the Angular application reads the user information, that is when the page is loaded. It answers questions once a backend service is registered for it. |
| `PUT /api/admin/domains/{id}` | `DomainRequest` | `DomainInfo` | Renames the domain and, when `enabled` is given, disables or enables it |
| `DELETE /api/admin/domains/{id}` | | empty | Allowed only while `deletable` is `true`. Removes the backend services of the domain as well. |

```bash
curl -X POST https://<host>/api/admin/domains \
  -H 'Content-Type: application/json' -H 'X-XSRF-TOKEN: <token>' --cookie '<session cookies>' \
  -d '{"name": "Transfer Agency", "enabled": true}'
```

```json
{
  "id": 5,
  "name": "Transfer Agency",
  "activeVersion": null,
  "backend": null,
  "enabled": true,
  "promptVersions": 0,
  "prompts": 0,
  "lastPrompt": null,
  "deletable": true,
  "createdBy": "A100001",
  "createdTimestamp": "2026-12-17T10:41:07.318402",
  "updatedBy": null,
  "updatedTimestamp": null
}
```

| Status | `detail` | Meaning |
|---|---|---|
| `400 Bad Request` | `name must not be blank`, `name size must be between 0 and 255` | The name is missing, blank or too long |
| `404 Not Found` | `Domain <id> not found` | Unknown domain |
| `409 Conflict` | `A domain named <name> already exists.` | The name is taken |
| `409 Conflict` | `Domain <name> has prompts and cannot be deleted. Disable it instead.` | Attempt to delete a domain that has prompt versions or prompts from users |

## 11. OpenAPI

| Address | Content |
|---|---|
| `/v3/api-docs` | OpenAPI 3.1 document of all operations |
| `/swagger-ui.html` | Swagger UI |

The operations of sections 5 to 10 carry a summary and are grouped as "Admin panel" and "GPM view". Both addresses can be switched off, see the [installation and deployment guide](SETUP.md), section 4.2.
