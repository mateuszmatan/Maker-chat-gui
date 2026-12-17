# Frontend Guide

| | |
|---|---|
| **Document** | Frontend guide |
| **Application** | `maker-chat-gui` (AIden), module `frontend` |
| **Applies to** | Version 1.0.0 |
| **Last updated** | 17 December 2026 |

## 1. Scope

This guide describes the user interface of AIden: its structure, its views, the use of the BBH v6 component library and the conventions of the code. It is written for developers who maintain or extend the module `frontend`. How to build and run the module is described in the [installation and deployment guide](SETUP.md); the REST API it consumes in the [API reference](API.md).

## 2. Overview

The user interface is an Angular 20 application built from standalone components. It is compiled into static files, packaged into the WAR of the application server and served from there. All data comes from the REST API under `/api` of the same server.

The application has three areas, shown as tabs at the top of the page:

| Tab | Route | Visible for | Purpose |
|---|---|---|---|
| Chat | `/chat` | Every user | Ask questions, read answers, browse earlier conversations |
| GPM | `/gpm` | Users with access to the GPM view | Global Production Management: the event log and the details of every request |
| Admin | `/admin` | Administrators | Prompt versions, metrics, the backend services with the status of the services, and the domains |

The tabs are independent views. GPM and Admin are loaded only when the user opens them. A user with access to the Chat only sees no tab bar. Which tabs a user sees follows from the permissions of the session, which are administered in AdminLite; the application has no user administration.

## 3. Structure

| Path under `frontend/` | Content |
|---|---|
| `src/app/app.component.*` | Page frame: v6 header, tab bar, content area, v6 footer |
| `src/app/app.routes.ts` | Routes and their access guards |
| `src/app/chat/` | Chat view with the domain picker, the message bubbles, the SQL of an answer and the history of conversations |
| `src/app/result/` | Result table of an answer with sorting and the export menu |
| `src/app/feedback/` | Rating of an answer |
| `src/app/gpm/` | GPM view: event table, and under `event-details/` the dialog with the stage pipeline and the communication path |
| `src/app/admin/` | Admin panel with the sections `prompts/`, `metrics/`, `services/` and `domains/` |
| `src/app/services/` | Access to the REST API, one service per area |
| `src/app/model/` | Types of the data exchanged with the API |
| `src/app/pipes/`, `src/app/shared/` | Date and duration formatting, the dialog component |
| `src/environments/` | Settings per build configuration |
| `src/styles.css` | Global styles and the colour palette |

## 4. Views

### 4.1 Chat

The user picks a domain and asks a question. The picker offers the enabled domains; a domain that an administrator disabled is not offered, see section 4.3. The answer is shown as a result table, or as a message when no table could be produced. The generated SQL is shown with the answer, also when its execution failed. A result can be sorted by column and exported as CSV or Excel; the export always contains all rows. Every answer can be rated once. The panel on the side lists the earlier conversations of the user; opening one restores its questions and answers.

When a service that the question needs is not running, the answer is the message of the application server that names the service, for example "KDB service is not responding (Connection refused).". The user interface shows it like every other message and needs no setting for this case.

### 4.2 GPM

The event table lists the requests of all users with the date and time of execution, the LAN ID, the first 30 characters of the prompt, the domain, the result and the duration.

| Function | Detail |
|---|---|
| Filter | LAN ID, text contained in the prompt, period, failed requests only. Without a period the last 30 days are shown. |
| Sort | By a click on a column header: date and time, LAN ID, prompt, domain, duration. Sorting happens on the server, across all pages. |
| Page | 25, 50 or 100 events per page |
| Details | The button "Show details" opens the dialog of the event |
| Reason of a failure | A failed event shows the message of its failure under the result "Failed", limited to 200 characters. A service that did not respond is therefore visible in the table. |
| Services that are not responding | A notice above the filters names every service that is not responding at that moment, with the reason and the time of its last response. The status is read every time the event list is read. The notice is absent while all services respond. |

The dialog of an event shows

- a summary: LAN ID, date and time, result, total time, prompt, domain, prompt version and request identifier,
- the **processing stages** as a pipeline: AIden GUI, AI Lab and the backend service that answered or was asked last, by its registered name, each with its result and the time it took,
- the **communication path**: every message of the request between the business user, the browser, the application server, AI Lab, the model, the backend service and the database, in the order it travelled, with the time of every measured step.

Pointing at a stage or at a step shows what it received and returned. The emphasis is on what explains a failure: for AIden GUI the metadata of the request and the prompt, for AI Lab the generated SQL or the rejection, for the data service the executed statement, the error of the database or the returned data table. The stage that stopped a request is selected when the dialog opens. Steps that were not reached, and steps whose outcome is not known to the application server, are marked as such. The model behind the path is described in [Architecture and request flow](ARCHITECTURE.md).

### 4.3 Admin

| Section | Functions |
|---|---|
| Prompts | The domains with their active version and their backend services, or "No service registered"; a disabled domain carries the label "Disabled". For the selected domain: all versions with status, text, author and date; "New version", "Edit", "Set as active" and "Delete". A version that requests have used is marked "Used by requests". It keeps its text and cannot be deleted; "Edit" opens its text and saves the changes as a new version, proposed as the active one when the edited version is active. A version that no request has used is edited in place. The active version cannot be deleted. |
| Metrics | For a period: prompts, failed requests, failure percentage and the 95th percentile of the response time in total, per day, per user and per domain, and the 95th percentile of AI Lab and of the data service. Failed requests are listed in the GPM view. |
| Services | Two tables. **Backend services**: one row for every registered service with its status, name, type, domain, place in the order of its domain ("Asked first of 2"), REST and health endpoint addresses, port, last response and response time, and the buttons "Edit" and "Remove". **Platform**: AI Lab, the audit database and the dictionary of sensitive terms. A status is a green dot with "Up and running", a red dot with "Not responding" and the reason, or "Not checked yet" for a service registered after the last check. A line above the tables states how many services are not responding. The status is read when the section opens, every 30 seconds while it is shown, with the button "Refresh" and after every change. |
| Domains | One row for every domain with its status (a green dot with "Enabled" or a grey dot with "Disabled"), name and identifier, active prompt version and number of versions, the time of the last prompt of a user with the number of prompts or "No prompt yet", the backend services of the domain or "No service registered", and the buttons "Edit", "Disable" or "Enable", and "Delete". A line above the table states how many domains are offered in the chat. |

A prompt version without a stored text is shown with the note that the prompt built into the application applies.

The button "Add service" of the section Services opens a dialog with the fields name, type ("SQL data service" or "IDF service"), domain, REST endpoint address, health endpoint address (preset to `/actuator/health`) and port. Each field explains its rule below it. "Edit" opens the same dialog with the values of the service. A rejected entry, for example a name that is taken or a REST endpoint address that names another port, is shown at the top of the dialog with the message of the application server, and the dialog stays open. "Remove" asks for confirmation in the row of the service. The rules are described in the [installation and deployment guide](SETUP.md), section 4.3. The domain list of the dialog marks a disabled domain with "(disabled)".

The button "Add domain" of the section Domains opens a dialog with the name and the check box "Enabled"; "Edit" opens the same dialog with the values of the domain. A name that is taken is shown at the top of the dialog with the message of the application server, and the dialog stays open. "Disable" asks for confirmation in the row of the domain; "Enable" takes effect at once. "Delete" asks for confirmation and states when the services of the domain are removed with it. For a domain with prompt versions or prompts from users the button "Delete" is not available, and a hint on it states that such a domain can only be disabled. The rules are described in the [API reference](API.md), section 10.

## 5. v6 component library

The application uses the BBH v6 packages wherever they offer a fitting component. The packages of the scope `@v6` are installed from the BBH npm registry, see the [installation and deployment guide](SETUP.md), section 3.2.

| Element | Package | Bound inputs and outputs | Used in |
|---|---|---|---|
| `v6-common-header-business` | `@v6/v6-business-components` | `tenant`, `hubName`, `userName` | Page frame |
| `v6-common-footer-business` | `@v6/v6-business-components` | `tenant`, `footerLinkUrl`, `hostApp` | Page frame |
| `v6-navigation` | `@v6/v6-navigation` | `pages` with `link` and `title`. No `tooltip` is set, so the tabs carry no help icon. | Tab bar Chat, GPM, Admin |
| `v6-table-tabs` | `@v6/v6-navigation` | `tabsConfig`, `selectedTabIndex`, `selectionChanged` | Sections of the Admin panel |
| `v6-details-summary` | `@v6/v6-details-summary` | `data` | Summary of an event, summary of the metrics |
| `v6-pop-over` | `@v6/v6-other-components` | `buttonTemplateRef`, `contentTemplateRef`, `header`, `customFooter`, `disabled`, `removeContentWhenClosed` | Domain picker |
| `v6-single-select` | `@v6/v6-other-components` | `items`, `searchPlaceholder`, `selectedItem` | Domain picker |
| `v6-calendar` | `@v6/v6-other-components` | `model`, `autoClose` | Period of the GPM view and of the metrics |
| `v6-loader` | `@v6/v6-other-components` | `coverParent` | Loading states |
| `v6-history-panel` | `@v6/v6-other-components` | `items`, `headerText` | Version history of a domain |
| `[v6Tooltip]` | `@v6/v6-other-components` | `v6Tooltip`, `v6TooltipDisabled` | Hints on disabled actions |
| `V6GlobalToastService` | `@v6/v6-toast` | | Notifications |
| `v6RegisterIcons` | `@v6/v6-icons` | | Icon set of the v6 components |

The inputs and outputs are those of the API reference of the library. The API reference names the components but not their elements; the element names of the table are those with which the application builds against the library inside the BBH network. When a later version of the library names an element differently, the template that uses it must be changed.

The header and the footer take the tenant, the name of the application and the link of the footer from `environment.commonHeaderFooter` and `environment.hubName` in `src/environments`. The header is created once, as soon as the name of the user is known, so that it receives all its inputs together and is drawn a single time. The values of `tenant` and `footerLinkUrl` are to be confirmed for each environment.

Tables with server-side sorting and paging, the dialogs and the forms are built with Bootstrap 5 classes and the styles of section 6.

## 6. Styling

The look of the application follows the BBH brand: dark blue and slate for structure, the BBH red for emphasis and for failures, generous white space and restrained borders.

- The colour palette is defined once, as CSS custom properties in `src/styles.css` (`--app-navy`, `--app-slate`, `--app-blue`, `--app-red`, `--app-success`, `--app-warning` and the neutral tones). The colours are those of the BBH logo and of the original chat styles. Components refer to the properties and never to colour values of their own.
- `src/styles.css` also holds the shared building blocks of the views: page frame (`app-page`), section titles, filter bars (`app-filters`), tables (`app-table`), status labels and empty states.
- Component style sheets contain only what is specific to one component.
- Layout uses flexible boxes and grids that adapt to the width of the window. Long text, such as prompts and SQL, wraps or scrolls inside its own area and does not widen the page.

## 7. Access to the API

| Service | Operations |
|---|---|
| `UserService` | `GET /api/user/info` |
| `AccessService` | `GET /api/access`; also provides the route guard `requiresAccessTo` |
| `ChatService` | `POST /api/chat`, `GET /api/chat-history/detailed/{groupId}` |
| `ChatHistoryService` | `GET /api/chat-history/all`, `GET /api/chat-history/meta-data/{groupId}` |
| `ExportService` | `GET /api/export/csv/{eventId}`, `GET /api/export/xlsx/{eventId}` |
| `FeedbackService` | `GET /api/feedback/reasons`, `POST /api/feedback` |
| `GpmApiService` | `GET /api/gpm/events`, `GET /api/gpm/events/{eventId}`, `GET /api/gpm/services` |
| `AdminApiService` | All operations under `/api/admin` |
| `NotificationService` | Shows success and error notifications |

The tabs and the route guards rely on `GET /api/access`. They are a convenience for the user; the application server enforces the same rules for every request.

## 8. Commands

Run in the directory `frontend`. The Gradle tasks that wrap these commands are listed in the [installation and deployment guide](SETUP.md), section 3.1.

| Command | Purpose |
|---|---|
| `npm start` | Development server |
| `npm run start:proxy` | Development server that forwards `/api` to an application server on `http://localhost:8080` |
| `npm run build` | Production build into `dist` |
| `npm test` | Unit tests in headless Chrome with coverage |

## 9. Tests

Unit tests are written with Jasmine and run with Karma in headless Chrome. Every component, service and pipe has a specification next to it (`*.spec.ts`). The build fails when the coverage of statements, branches, functions or lines falls below 80%. Details are in the [testing guide](TESTING.md).

## 10. Conventions

- Standalone components; no NgModules of the application.
- State of a view in signals (`signal`, `computed`); inputs and outputs with `input()` and `output()`.
- Templates use the built-in control flow (`@if`, `@for`, `@switch`).
- HTTP access belongs in the services of `src/app/services`.
- Types of API data in `src/app/model`, named like the types of the [API reference](API.md).
- No comments in the code. Names of components, methods and tests carry the intent.
- Interactive elements of the GPM view and of the Admin panel are reachable by keyboard and carry a label for assistive technology. New elements keep to this.
