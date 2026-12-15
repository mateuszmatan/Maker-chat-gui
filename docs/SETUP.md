# Installation and Deployment Guide

| | |
|---|---|
| **Document** | Installation and deployment guide |
| **Application** | `maker-chat-gui` (AIden) |
| **Applies to** | Version 1.0.0 |
| **Last updated** | 15 December 2026 |

## 1. Scope

This guide describes how to build, configure, run and deploy AIden. The application is built and run inside the BBH network. The guide is written for developers and for the engineers who operate the application. The structure of the two modules is described in the [backend guide](BACKEND.md) and the [frontend guide](FRONTEND.md), the REST API in the [API reference](API.md).

## 2. Prerequisites

| Requirement | Detail |
|---|---|
| Java | JDK 17. The sources are compiled at language level 17. |
| Gradle | The Gradle wrapper of the source repository (`./gradlew`), or a local Gradle 8 installation. |
| Node.js and npm | Node.js 20.19 or later and npm 10. The pipeline installs Node.js 20.19.5. |
| Chrome | Only for the frontend unit tests, see the [testing guide](TESTING.md), section 4.2. |
| Dependency repositories | The BBH Nexus repository for Java libraries and Gradle plugins, and the BBH npm registry, which also serves the `@v6` packages. |
| Audit database | Oracle schema with the tables listed in the [backend guide](BACKEND.md), section 7. |
| AI Lab | Endpoint and access token of the AI Lab workflow service. |
| Data services | One Maker-chat data service per database, for example Maker-chat Service KDB. |
| BBH single sign-on | Provided by the BBH platform libraries. |
| Container platform | OpenShift and the BBH Jenkins pipelines, for deployments to the R&D, QC and production environments. |

The audit database, AI Lab, the data services and IDF belong to the environments. A run on a workstation with the profile `local` needs none of them, see section 5.

If a checkout does not contain the `gradle/wrapper` directory, `./gradlew` stops with `Could not find or load main class org.gradle.wrapper.GradleWrapperMain`. In that case use a local Gradle installation and replace `./gradlew` with `gradle` in the commands below.

## 3. Build

The repository is one Gradle build with two modules. The module `frontend` wraps the npm and Angular commands in Gradle tasks; the module `backend` builds the application server and packages the built frontend into the WAR.

### 3.1 Gradle tasks

| Task | What it does |
|---|---|
| `:frontend:installNpmCIDeps` | Installs the frontend dependencies: `npm ci` when `frontend/package-lock.json` exists, `npm install` otherwise |
| `:frontend:buildAngular` | Production build of the Angular application into `frontend/dist` |
| `:frontend:testAngular` | Frontend unit tests in headless Chrome with coverage. The task is skipped when the environment variable `CHROME_BIN` does not point to an existing file. |
| `:frontend:copyToBackend` | Copies `frontend/dist` into `backend/src/main/resources/static`, from where the WAR serves it |
| `:backend:test` | Backend tests of all levels and the coverage report |
| `:backend:check` | `test` and the coverage requirement of 60%, see the [testing guide](TESTING.md) |
| `:backend:bootWar` | Builds the frontend, copies it to the backend and packages `backend/build/libs/makerchat.war` |
| `:backend:bootRun` | Starts the application server from the build directory, with the development dependencies on the class path. This is the way to run the profile `local`, see section 5.1. |
| `publish` | Publishes the WAR to the artifact repository |
| `sonar` | Static analysis. The access token is read from the environment variable `SONAR_AUTH_TOKEN`. |

### 3.2 Commands

```bash
./gradlew clean check                     # backend tests and coverage requirement
CHROME_BIN=<path-to-chrome> ./gradlew :frontend:testAngular
./gradlew :backend:bootWar                # frontend build and WAR
```

Dependencies and Gradle plugins are resolved from the BBH Nexus repository. npm must be configured for the BBH npm registry, because the `@v6` packages are published there only. The pipeline sets the registry through the environment variable `npm_config_registry`. The file `gradle.properties` contains the proxy settings of the BBH network for Gradle.

### 3.3 Lock file of the frontend

`frontend/package-lock.json` records the version of every package and the registry it was installed from, including the `@v6` packages. It is generated with `npm install` in the directory `frontend` and committed, so that the pipelines install the same versions on every run.

`npm ci` stops when the lock file does not match `package.json`. After every change of the dependencies in `package.json`, run `npm install` in the directory `frontend` and commit the updated lock file together with the change.

### 3.4 Version of the artifact

The version defaults to `1.0.0-SNAPSHOT`. The pipelines set it with `-PartifactVersion=<version>`.

### 3.5 Build results

| Result | Location |
|---|---|
| Executable WAR | `backend/build/libs/makerchat.war` |
| Backend test report | `backend/build/reports/tests/test/index.html` |
| Backend coverage report | `backend/build/reports/jacoco/test/html/index.html` |
| Frontend bundle | `frontend/dist` |
| Frontend coverage report | `frontend/coverage/index.html` |

## 4. Configuration

The application server is configured through Spring Boot properties in `backend/src/main/resources`. The file `application.yaml` holds the settings that are common to all environments; a profile file adds the settings of one environment.

### 4.1 Profiles

| Profile | File | Use |
|---|---|---|
| `local` | `application-local.yml` | Workstation. Single sign-on is switched off (`auth2.noAuth`) and the user is taken from `auth2.properties.userProfile`. The audit database is an H2 database in memory with sample data, see section 5. |
| `rd` | `application-rd.yml` | R&D environment |
| `qc` | `application-qc.yml` | QC environment |
| `prod` | `application-prod.yml` | Production |
| `test` | `backend/src/test/resources/application-test.yml` | Automated tests |

### 4.2 Settings

| Property | Default | Description |
|---|---|---|
| `server.port` | `8080` | HTTP port |
| `db.audit.url`, `db.audit.username`, `db.audit.driverClassName` | per profile | Connection to the audit database. A URL that starts with `jdbc:h2:mem:` selects the embedded database of section 4.6. |
| `db.audit.defaultSchema` | per profile | Schema that holds the audit tables. When empty, the tables are resolved in the schema of the database account. |
| `db.audit.timeZone` | per profile | Time zone in which timestamps are stored |
| `db.audit.showSql` | `false` | Writes every SQL statement of the application server to the log |
| `ois.entries.auditPassword.*` | per profile | Entry of the BBH password store from which the password of the audit database account is read |
| `api.ai-lab.url`, `api.ai-lab.token` | per profile | Endpoint and access token of AI Lab |
| `api.ai-lab.timeoutSeconds` | `120` | Longest time the application server waits for AI Lab |
| `api.backends.<name>.label` | | Name of a data service as shown in the GPM view and the Admin panel |
| `api.backends.<name>.url` | | Complete address of the query operation of the data service |
| `api.backends.<name>.domains` | | Identifiers of the domains that are served by the data service |
| `api.kdb-service.baseUrl`, `api.kdb-service.endpoint.querySql` | per profile | Address of Maker-chat Service KDB. The entry `api.backends.kdb.url` is composed from these two values. |
| `api.oracle-service.baseUrl`, `api.oracle-service.endpoint.querySql` | | Address of the data service for Oracle. The entry `api.backends.oracle.url` is composed from these two values. |
| `api.data-service-timeout` | `120s` | Longest time the application server waits for a data service or for IDF |
| `api.idf-service.*` | per profile | Address and retry settings of IDF |
| `api.status-check-timeout` | `5s` | Longest time the status check of section 8.1 waits for the answer of one service |
| `api.status-check-reuse` | `5s` | Time for which the result of a status check is reused before the services are asked again |
| `api.fund-accounting.domainId` | per profile | Identifier of the Fund Accounting domain in the configuration tables |
| `war.data-table.messages-max-count` | `50` | Number of rows of a result that are sent to the browser |
| `access.admin-permission` | `admin` | Name of the permission that opens the Admin panel |
| `access.gpm-permission` | `gpm` | Name of the permission that opens the GPM view |
| `cors.allowedOrigins` | | Origin that may call the API from a browser on another host |
| `auth2.*` | per profile | Settings of the BBH single sign-on library |
| `apigee.client.*` | per profile | Client of the BBH entitlement API |
| `splunkConfig.*` | per profile | Settings of the BBH monitoring library |
| `logging.level.com.bbh.securityrequest.validatesession.SessionValidator` | `WARN` | Log level of the session validation of the BBH single sign-on library, see section 8.2 |
| `springdoc.swagger-ui.path` | `/swagger-ui.html` | Address of Swagger UI |
| `springdoc.swagger-ui.enabled`, `springdoc.api-docs.enabled` | `true` | Serve Swagger UI and the OpenAPI document |

Every property can also be passed on the command line, for example `--api.data-service-timeout=60s`, or as an environment variable in the notation of Spring Boot, for example `API_DATA_SERVICE_TIMEOUT=60s`.

### 4.3 Registering a data service

Every database has its own data service. The application server selects the service by the domain of the question. A further database is connected by configuration only:

```yaml
api:
  backends:
    kdb:
      label: KDB
      url: ${api.kdb-service.baseUrl}${api.kdb-service.endpoint.querySql}
      domains: [2]
    oracle:
      label: Oracle
      url: ${api.oracle-service.baseUrl}${api.oracle-service.endpoint.querySql}
      domains: [5, 6]
```

A domain belongs to at most one data service. A data service must implement the contract described in the [backend guide](BACKEND.md), section 5.1. The entry `oracle` exists in `application.yaml` without domains; it becomes active as soon as domains are assigned to it.

### 4.4 Permissions

Users, their permissions and their roles are administered in AdminLite. The application reads the product permissions of the signed-in user from the session of the BBH single sign-on and has no user administration of its own. Set `access.admin-permission` and `access.gpm-permission` of section 4.2 to the names of the AdminLite permissions that open the Admin panel and the GPM view; an administrator also sees the GPM view. The rules are described in the [backend guide](BACKEND.md), section 6.

### 4.5 Credentials

Credentials such as tokens, passwords and client secrets belong to the environment and not to the source repository.

- On a workstation, the application server reads a file named `.env` from the working directory at start-up; with `:backend:bootRun` this is the directory `backend`. The file is excluded from version control. Every entry is a property, for example `api.ai-lab.token=<token>`. The file takes precedence over `application.yaml`, and the file of the active profile takes precedence over `.env`. A value that the profile file sets is therefore replaced on the command line or by an environment variable, see section 4.2.
- On OpenShift, provide credentials to the Deployment as environment variables from a Secret.
- The password of the audit database account is not configured as a property. It is read from the BBH password store through the entry `ois.entries.auditPassword`.

### 4.6 Audit database

| Database | Selected by | Schema and data |
|---|---|---|
| Oracle | Every value of `db.audit.url` that does not start with `jdbc:h2:mem:`. This is the case in the profiles `rd`, `qc` and `prod`. | The application server does not create or change database objects. The schema with the tables of the [backend guide](BACKEND.md), section 7, must exist before the first start. The password of the account is read from the BBH password store. |
| Embedded H2 database in memory | A value of `db.audit.url` that starts with `jdbc:h2:mem:`. This is the case in the profile `local`. | The application server creates the tables from its entities and fills them from the script `backend/src/main/resources/db/sample-data.sql` at every start. The data is kept in the memory of the process and is lost when the application server stops. The BBH password store is not read. |

Tables are created and the script is run for the embedded database only. Neither can happen in a database with another URL.

At start-up the application server checks that every table is reachable and writes the result to the log with the prefix `[DB-DIAG]`.

## 5. Run on a workstation

### 5.1 Application server

```bash
./gradlew :frontend:copyToBackend :backend:bootRun --args="--spring.profiles.active=local"
```

The command builds the frontend, copies it into the resources of the backend and starts the application server with the profile `local`. The application is then available at `http://localhost:8080`. Once the frontend has been copied, `:backend:bootRun` alone starts the application server with the same user interface. In an IDE, run the class `MakerChatApplication` of the module `backend` with the active profile `local`.

The profile `local` needs no further configuration and no other service:

| Aspect | Behaviour in the profile `local` |
|---|---|
| User | Every request is signed in as the user defined under `auth2.properties.userProfile`. The permissions listed there open the Admin panel and the GPM view. |
| Audit database | An H2 database in the memory of the process, created and filled with sample data at every start, see section 5.2 |
| AI Lab, data services, IDF | The addresses of `application-local.yml` are used as they are. None of the services has to be running, see section 5.3. |

H2 is declared as a development dependency (`developmentOnly`). It is on the class path of `:backend:bootRun` and of an IDE, and it is not packaged into the WAR. The WAR is therefore started with a profile whose audit database is Oracle, and not with the profile `local` as delivered.

### 5.2 Sample data

The script `backend/src/main/resources/db/sample-data.sql` fills the embedded database with a history that can be explored in all three tabs.

| Data | Content |
|---|---|
| Domains | Foreign Exchange and Fund Accounting Central Pricing, each with an active prompt version. Foreign Exchange has a second version that is not active. |
| Users | The user of the profile `local` and three further users |
| Conversations | 40 conversations with 47 questions from the last 13 days. 15 conversations in both domains belong to the user of the profile `local` and appear in the history of the Chat view. |
| Outcomes | Result tables, questions rejected by the model, a database error, questions without a prepared query, and questions that failed because the data service, AI Lab or IDF did not respond |
| Reference data | The role mapping of the two domains and the reasons for negative feedback |

All dates of the script are relative to the moment of the start, so the history is recent at every start. The active prompt versions carry no text of their own, so a question that reaches AI Lab is sent with the prompt built into the application. Everything that is entered while the application server runs is kept until it stops.

### 5.3 Services that are not running

The application server starts and stays in operation when a data service, IDF or AI Lab is not running. No replacement service and no separate configuration is used in that case.

| Situation | Behaviour |
|---|---|
| Start-up | The start-up does not wait for any of these services. The dictionary of sensitive terms is requested from IDF in the background, every 60 seconds until IDF answers. |
| A question needs a service that does not respond | The question is answered with `<service> is not responding (<reason>).`, for example `KDB service is not responding (Connection refused).` The event is recorded as failed with this message. |
| Admin panel | The section Services shows the service with a red status, the reason and the time of its last response |
| GPM view | A notice above the event table names every service that is not responding. The failed events show their message in the table. |

The same applies in every environment, see section 8.1.

### 5.4 Oracle as the audit database of a local run

To run the profile `local` against an Oracle schema, pass the connection on the command line:

```bash
./gradlew :backend:bootRun --args="--spring.profiles.active=local --db.audit.url=jdbc:oracle:thin:@//<host>:<port>/<service name> --db.audit.driverClassName=oracle.jdbc.OracleDriver --db.audit.username=<account> --db.audit.defaultSchema=<schema>"
```

The same values can be set as the environment variables `DB_AUDIT_URL`, `DB_AUDIT_DRIVERCLASSNAME`, `DB_AUDIT_USERNAME` and `DB_AUDIT_DEFAULTSCHEMA`, for example in the run configuration of an IDE. The file `.env` cannot replace them, because the profile file takes precedence over it, see section 4.5.

The password of the account is then read from the BBH password store through the entry `ois.entries.auditPassword`, and the application server neither creates tables nor loads the sample data.

### 5.5 Frontend development server

For work on the user interface, start the application server as in section 5.1 and the Angular development server next to it. The development server reloads on every change and forwards requests under `/api` to `http://localhost:8080`.

```bash
cd frontend
npm run start:proxy
```

The user interface is then available at `http://localhost:4200`.

### 5.6 Verify the start

| Check | Address | Expected result |
|---|---|---|
| User interface | `http://localhost:8080/` | The Chat view with the two domains of the user and, in the profile `local`, the sample conversations in the history |
| Session | `http://localhost:8080/api/access` | The LAN ID of the user and the areas the user may open |
| API description | `http://localhost:8080/swagger-ui.html` | Swagger UI with the groups "Admin panel" and "GPM view" |
| Services | The section Services of the Admin tab | One row per service. The audit database is up and running; a service that is not running is shown as not responding. |
| Request flow | Ask a question in the Chat view, then open the GPM tab | The event appears at the top of the table; its details show the communication path with timings. When a service the question needs is not running, the answer and the event carry the message that the service is not responding. |

## 6. Container image

The image is defined in `Dockerfile`.

| Aspect | Detail |
|---|---|
| Base image | Java 17 runtime image from the BBH image registry |
| Application | The build context must contain the WAR under the name `maker-chat-gui.war` |
| User | A dedicated non-root user and group are created in the image |
| Port | `8080` |

| Environment variable of the image | Default | Purpose |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `rd` | Configuration profile |
| `APP_PORT` | `8080` | HTTP port |
| `JAVA_OPTS` | `-Xms256m -Xmx512m` | JVM options |

## 7. Deployment to OpenShift

The repository contains two sets of Jenkins pipelines.

### 7.1 DevSecOps pipelines

`Jenkinsfile`, `Jenkinsfile-extended` and `Jenkinsfile-security` call the shared BBH DevSecOps library. Their behaviour is defined by the project entry `AIden-gui` in `config.yaml`:

| Section of `config.yaml` | Content |
|---|---|
| `build` | Gradle tasks `:frontend:installNpmCIDeps`, `:frontend:buildAngular` and `:frontend:copyToBackend`; location of the WAR |
| `tests.unitTests` | Gradle tasks `clean`, `:frontend:testAngular`, `test` and `:backend:bootWar`. The task `test` runs the backend tests of all levels. |
| `coverage` | At least 60% line coverage, read from the JaCoCo report of the backend |
| `tests.smoke` | A separate Jenkins job, required |
| `tests.regression`, `tests.performance` | Not required, no job configured |
| `tools` | SonarQube analysis and Nexus IQ scan |
| `deploy.openshift` | Image build with `Dockerfile` and `bc.yaml`, deployment with `deploy.yaml` |

### 7.2 Step pipelines

| Step | Pipeline | What it does | Parameters |
|---|---|---|---|
| 1. Build the artifact | `Jenkinsfile-artifact` | Checks out the branch, installs Node.js and npm into the workspace, runs the backend tests, builds and tests the frontend, packages the WAR and publishes it to Nexus | `buildType` (`SNAPSHOT` or `RELEASE`), `buildBranch`, `buildVersion` |
| 2. Build the image | `Jenkinsfile-docker` | Downloads the WAR of the given version from Nexus, builds the image with the OpenShift BuildConfig of `bc.yaml` and pushes it to the image registry | `deployVersion` |
| 3. Deploy to R&D | `Jenkinsfile-rd` | Tags the image for the environment and rolls out the Deployment | `deployVersion` |
| 4. Deploy to QC | `Jenkinsfile-qc` | As above, for QC | `deployVersion` |
| 5. Deploy to production | `Jenkinsfile-prod` | Copies the image to the production registry and rolls out the Deployment | `deployVersion` |

Environment-specific values, such as OpenShift projects, route host names and image repositories, are kept in `params.groovy`; shared pipeline steps are in `helper.groovy`.

Step 1 runs the backend tests with `:backend:test`. The coverage requirement is enforced by `:backend:check`, see the [testing guide](TESTING.md), section 5.

Steps 2 to 5 copy images between registries with Skopeo. The Jenkins agent must provide the registry logins in the file `/etc/secrets/nexus-push-secret/.dockerconfigjson`.

### 7.3 Deployed resources

The deployment pipelines process the template `deploy.yaml`, which creates:

| Resource | Detail |
|---|---|
| Deployment | One replica, strategy `Recreate`, container port `8080`, memory limit from the pipeline parameters, readiness probe on `/actuator/health/readiness` |
| Service | Port `80`, forwarding to container port `8080` |
| Route | TLS terminated at the edge, host name from the pipeline parameters |

The application server keeps the domain context of signed-in users in memory, see the [backend guide](BACKEND.md), section 10. Keep the Deployment at one replica as long as this is the case.

### 7.4 Verification after a deployment

1. The rollout completes and the pod reports ready.
2. The log contains `[DB-DIAG]` lines that report every audit table as reachable.
3. The user interface opens and shows the domains of the signed-in user.
4. A question in the Chat view returns a result table.
5. The event of that question appears in the GPM view. Its details show all steps as successful, and the trace identifier of the data service equals the request identifier of the event.
6. The section Services of the Admin panel shows every service, the audit database and the dictionary of sensitive terms as up and running, and the GPM view shows no notice about a service.

## 8. Operation

### 8.1 Health and status of the services

| Endpoint | Use |
|---|---|
| `/actuator/health/readiness` | Readiness probe of the Deployment |
| `/api/admin/services`, `/api/gpm/services` | Status of the services the application server calls, shown in the section Services of the Admin panel and in the notice of the GPM view. See the [API reference](API.md), section 8. |

The application server does not depend on the data services, on IDF or on AI Lab at start-up, and the readiness probe does not check them. Their status is determined on request:

| Row of the status | How it is determined |
|---|---|
| Data service, one row for every service that serves a domain | `GET` on the path `/actuator/health` of the host of the service |
| IDF service | `GET` on the path `/actuator/health` of the host of IDF |
| AI Lab | `GET` on the configured address of AI Lab |
| Audit database | A connection is opened and validated |
| DLP dictionary | Up once the dictionary of sensitive terms has been loaded from IDF |

A service is up and running when it answers with an HTTP status below 500 within `api.status-check-timeout`. Any such answer shows that the service is reached and able to answer, so a status such as 404 or 405 also counts; the status is shown with the row. A service is not responding when it cannot be reached, does not answer in time or answers with a status of 500 or above. The check sends no question and no SQL.

A check is made when the status is requested, and its result is reused for `api.status-check-reuse`. The user interface requests the status every time the GPM view reads the event list, when the section Services is opened and every 30 seconds while that section is shown. The time of the last response of a service is kept in memory since the start of the application server.

### 8.2 Logging

| Prefix or text | Meaning |
|---|---|
| `[DB-CONFIG]`, `[JPA-CONFIG]` | Database connection and persistence settings at start-up. Passwords are not logged. |
| `[DB-DIAG]` | Result of the check that every audit table is reachable |
| `[USER-INFO]` | Resolution of the signed-in user and of the user's domains |
| `[SERVICE-STATUS]` | A service changed between responding and not responding in the status check of section 8.1. One entry per change. |
| `DLP dictionary ...` | Loading of the dictionary of sensitive terms after the start: one warning when IDF does not respond, one entry when the dictionary is loaded |
| `... for Event ID: <id>` | Progress and failures of one request. The event ID is the key of the event in the GPM view. |

The log contains the full text of questions and of generated SQL. Handle the log with the same care as the data the statements refer to. The BBH monitoring library forwards selected entries to Splunk.

The session validation of the BBH single sign-on library (`SessionValidator`) writes informational entries for every validation. Its log level is set to `WARN` in `application.yaml`, so these entries are not written and its warnings and errors still are. The level is changed with the property `logging.level.com.bbh.securityrequest.validatesession.SessionValidator`.

### 8.3 Security

- Every request requires an authenticated session of the BBH single sign-on.
- Requests that change data must carry the CSRF token: the value of the cookie `XSRF-TOKEN` in the header `X-XSRF-TOKEN`. The Angular application does this automatically.
- The session cookie is restricted to same-site requests.
- The Admin panel and the GPM view are protected by permission, see the [backend guide](BACKEND.md), section 6.
- Swagger UI and the OpenAPI document are served in every environment. They can be switched off with the two `springdoc` properties of section 4.2.

### 8.4 Limits

| Limit | Value | Setting |
|---|---|---|
| Wait for AI Lab | 120 seconds | `api.ai-lab.timeoutSeconds` |
| Wait for a data service or for IDF | 120 seconds | `api.data-service-timeout` |
| Wait for one service in the status check | 5 seconds | `api.status-check-timeout` |
| Size of one answer of a data service | 16 MB | Fixed in `WebClientConfig` |
| Rows of a result sent to the browser | 50 | `war.data-table.messages-max-count` |
| Rows of a result shown in the event details of the GPM view | 50 | Fixed in `EventLogService` |
| Events considered by one metrics request | The 100,000 most recent events of the period | Fixed in `EventLogService` |

An export to CSV or Excel contains all rows of a result.

## 9. Troubleshooting

| Symptom | Cause | Action |
|---|---|---|
| `./gradlew` stops with `GradleWrapperMain` not found | The checkout has no `gradle/wrapper` directory | Use a local Gradle installation, section 2 |
| The installation of the frontend dependencies fails with `E404` for a package of the scope `@v6` | npm is not configured for the BBH npm registry | Configure the registry and install again, section 3.2 |
| `npm ci` reports that `package.json` and `package-lock.json` are not in sync | A dependency was changed in `package.json` without the lock file | Run `npm install` in the directory `frontend` and commit the lock file, section 3.3 |
| `:frontend:testAngular` prints `Skipping testAngular: CHROME_BIN not set or not found.` | The environment variable does not point to an existing file | Set `CHROME_BIN` to the Chrome binary, see the [testing guide](TESTING.md), section 4.2 |
| Start-up with the profile `local` fails with `Could not load JDBC driver class [org.h2.Driver]` | The WAR was started with the profile `local`. H2 is a development dependency and is not part of the WAR. | Start the application server with `:backend:bootRun` or from an IDE, section 5.1 |
| A question is answered with `<service> is not responding` | The service could not be reached, did not answer in time or answered with HTTP 502, 503 or 504 | Open the section Services of the Admin panel for the reason and the time of the last response, then check the service and its address in the configuration |
| Start-up fails with `OIS auditPassword password is not initialized` | The password of the audit database account could not be read from the BBH password store | Check the entry `ois.entries.auditPassword` of the profile |
| `[DB-DIAG]` reports a missing table, or a request fails with `ORA-00942` | The audit tables are not in the configured schema, or the database account has no grant | Check `db.audit.defaultSchema` and the grants of the account |
| A question is answered with "something went wrong" and an event ID | The request could not be prepared, for example because the domain context of the user is not loaded | Reload the application so that the user information is read again, then open the event in the GPM view |
| Answers of a data service fail for large results | The answer exceeds 16 MB | Narrow the question, section 8.4 |
| The Admin or GPM tab is missing | The session of the user does not carry the permission | Check the permissions of the user in AdminLite and the two permission names, section 4.4 |
| A request that changes data is answered with HTTP 403 without a problem document | The CSRF token is missing | Send the header `X-XSRF-TOKEN`, section 8.3 |
