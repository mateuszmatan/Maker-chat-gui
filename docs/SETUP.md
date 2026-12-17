# Installation and Deployment Guide

| | |
|---|---|
| **Document** | Installation and deployment guide |
| **Application** | `maker-chat-gui` (AIden) |
| **Applies to** | Version 1.0.0 |
| **Last updated** | 17 December 2026 |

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
| Audit database | Oracle schema with the tables listed in the [backend guide](BACKEND.md), section 7, including the changes of the database changelog, see section 4.7. |
| AI Lab | Endpoint and access token of the AI Lab workflow service. |
| Backend services | One Maker-chat data service per database, for example Maker-chat Service KDB, and IDF. They are registered in the Admin panel, see section 4.3. |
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
| `:backend:bootRun` | Builds the frontend, copies it to the backend and starts the application server from the build directory, with the development dependencies on the class path. This is the way to run the profile `local`, see section 5.1. The task needs Node.js and npm, like the frontend build. |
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

The block `overrides` of `package.json` fixes the versions of the transitive packages `@babel/types` and `@babel/helper-validator-identifier` for the build inside the BBH network. A change of this block also requires a new lock file.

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
| `api.data-service-timeout` | `120s` | Longest time the application server waits for one backend service |
| `api.idf-service.endpoint.querySensitiveData` | `/api/query/sensitive` | Path of the operation of an IDF service that returns the dictionary of sensitive terms. The path is appended to the host and port of every registered IDF service. |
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
| `spring.liquibase.enabled` | `false` | Applies the database changelog to the audit database at start-up, see section 4.7. The embedded database receives the changelog whatever the value. |
| `spring.liquibase.change-log` | `classpath:db/changelog/db.changelog-master.yaml` | Database changelog |
| `spring.liquibase.analytics-enabled` | `false` | Usage reports of Liquibase to its vendor. They stay switched off. |

Every property can also be passed on the command line, for example `--api.data-service-timeout=60s`, or as an environment variable in the notation of Spring Boot, for example `API_DATA_SERVICE_TIMEOUT=60s`.

The addresses of the backend services are not configuration properties. They are registered in the Admin panel, see section 4.3.

### 4.3 Backend services

The backend services answer the questions of the domains: one Maker-chat data service per database, and IDF. They are registered at run time in the section Services of the Admin panel with the button **Add service**, and stored in the table `DIM_BACKEND_SERVICE` of the audit database. A registration, a change and a removal take effect with the next question; no restart and no change of a configuration file is needed.

| Field | Rule |
|---|---|
| Name | Required, at most 100 characters, unique. The name is shown in the chat when the service does not respond, in the GPM view and in the Admin panel. |
| Type | `SQL data service`: receives the SQL that AI Lab generates and answers with rows, as described in the [backend guide](BACKEND.md), section 5.1. `IDF service`: receives the prepared SPARQL queries of its domain and provides the dictionary of sensitive terms. |
| Domain | The domain whose questions the service answers |
| REST endpoint address | Required, at most 500 characters. The complete address of the query operation, starting with `http://` or `https://`, without user name, password or fragment, for example `http://<host>/api/kdb/query`. |
| Health endpoint address | Required, at most 500 characters. A path such as `/actuator/health`, which is resolved against the host and port of the REST endpoint, or a complete address. |
| Port | Required, 1 to 65535. The port is applied to the REST endpoint and to a health path. A REST endpoint address that names another port is rejected. A complete health address keeps its own port, so a health endpoint on a management port is possible; without a port it receives the port of the service. |

Several services can serve one domain. They are asked in the order in which they were registered. When a service does not respond (no connection, no answer within `api.data-service-timeout`, or HTTP 502, 503 or 504), the next service of the same type is asked. An answer of a service, including an error of the database, is final and is not repeated at the next service. A domain with SQL data services takes the AI Lab route; a domain with IDF services only is answered with prepared queries; a question in a domain without any service is answered with `No backend service is registered for this domain. An administrator can add one in the Admin panel under Services.`

The same operations are available through the API, see the [API reference](API.md), section 9.

After the first deployment of this version, register the services of the environment once. Until then, every question is answered with the message above. The registrations of the R&D, QC and production environments are independent, because each environment has its own audit database.

| Service | Type | Domain | REST endpoint address | Health endpoint address |
|---|---|---|---|---|
| Maker-chat Service KDB | SQL data service | Foreign Exchange | Address of the operation `/api/kdb/query` of the service | `/actuator/health` |
| IDF | IDF service | Fund Accounting Central Pricing | Address of the operation `/api/query` of IDF | `/actuator/health` |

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
| Oracle | Every value of `db.audit.url` that does not start with `jdbc:h2:mem:`. This is the case in the profiles `rd`, `qc` and `prod`. | The application server does not create or change database objects. The schema with the tables of the [backend guide](BACKEND.md), section 7, and the changes of the database changelog must exist before the first start, see section 4.7. The password of the account is read from the BBH password store. |
| Embedded H2 database in memory | A value of `db.audit.url` that starts with `jdbc:h2:mem:`. This is the case in the profile `local`. | Liquibase creates the tables from the database changelog, and the script `backend/src/main/resources/db/sample-data.sql` fills them at every start. The data is kept in the memory of the process and is lost when the application server stops. The BBH password store is not read. |

The sample data is loaded into the embedded database only; it cannot be loaded into a database with another URL. The tables that already exist in the Oracle schema are created by the changelog for the embedded database only, see section 4.7.

At start-up the application server checks that every table is reachable and writes the result to the log with the prefix `[DB-DIAG]`.

### 4.7 Database changelog

The structure of the audit database is described by the Liquibase changelog `backend/src/main/resources/db/changelog/db.changelog-master.yaml`.

| File | Change sets | Applied to |
|---|---|---|
| `001-audit-schema-of-the-embedded-database.yaml` | The eleven audit tables that already exist in the Oracle schema of the environments | The embedded H2 database only (`dbms: h2`). On Oracle these change sets are skipped. |
| `002-backend-service-registry.yaml` | The table `DIM_BACKEND_SERVICE` with its index, and the column `BACKEND_SERVICE_NAME` of `FCT_EVENT_LOG` | Every database |
| `003-domain-administration.yaml` | The column `DISABLED_TIMESTAMP` of `DIM_DOMAIN_REGISTRY`, and one update that disables every domain other than the domains 2 and 3 | Every database |

Liquibase records the applied change sets in the tables `DATABASECHANGELOG` and `DATABASECHANGELOGLOCK` of the schema and applies every change set once.

Liquibase is switched off by default (`spring.liquibase.enabled: false`) because the database account of the application normally has no privilege to create tables. The embedded database of section 4.6 is the exception: it receives the changelog at every start, whatever the setting. A run of the profile `local` against Oracle, as in section 5.4, therefore changes nothing in the Oracle schema. The changes for Oracle are applied before the first start of this version, because the application server writes the column `BACKEND_SERVICE_NAME` with every question and reads the column `DISABLED_TIMESTAMP` whenever it reads a domain. There are two ways:

1. Start the application server once with an account that may change the audit schema. Liquibase then connects with this account; the application itself keeps its own account. The values can also be set as the environment variables `SPRING_LIQUIBASE_ENABLED`, `SPRING_LIQUIBASE_URL`, `SPRING_LIQUIBASE_USER`, `SPRING_LIQUIBASE_PASSWORD` and `SPRING_LIQUIBASE_DEFAULT_SCHEMA`.

   ```bash
   java -jar makerchat.war --spring.profiles.active=<profile> \
     --spring.liquibase.enabled=true \
     --spring.liquibase.url=<JDBC URL of the audit database> \
     --spring.liquibase.user=<account that owns the audit schema> \
     --spring.liquibase.password=<password> \
     --spring.liquibase.default-schema=<audit schema>
   ```

2. Give the changelog to the database administrators, who apply it with the Liquibase command line (`update`), or generate the statements for a review with `update-sql`.

For Oracle the changelog produces these statements:

```sql
CREATE TABLE DIM_BACKEND_SERVICE (
    SERVICE_ID NUMBER(38, 0) GENERATED BY DEFAULT AS IDENTITY NOT NULL,
    SERVICE_NAME VARCHAR2(100) NOT NULL,
    SERVICE_TYPE VARCHAR2(20) NOT NULL,
    DOMAIN_ID NUMBER(38, 0) NOT NULL,
    ENDPOINT_URL VARCHAR2(500) NOT NULL,
    HEALTH_URL VARCHAR2(500) NOT NULL,
    SERVICE_PORT INTEGER NOT NULL,
    CREATED_TIMESTAMP TIMESTAMP NOT NULL,
    CREATED_BY VARCHAR2(100),
    UPDATED_TIMESTAMP TIMESTAMP,
    UPDATED_BY VARCHAR2(100),
    CONSTRAINT PK_BACKEND_SERVICE PRIMARY KEY (SERVICE_ID),
    CONSTRAINT UK_BACKEND_SERVICE_NAME UNIQUE (SERVICE_NAME));

CREATE INDEX IX_BACKEND_SERVICE_DOMAIN ON DIM_BACKEND_SERVICE(DOMAIN_ID);

ALTER TABLE FCT_EVENT_LOG ADD BACKEND_SERVICE_NAME VARCHAR2(100);

ALTER TABLE DIM_DOMAIN_REGISTRY ADD DISABLED_TIMESTAMP TIMESTAMP;

UPDATE DIM_DOMAIN_REGISTRY SET DISABLED_TIMESTAMP = CURRENT_TIMESTAMP WHERE DOMAIN_ID NOT IN (2, 3);
```

The update runs once. Before the domains were administered, the chat offered the domains 2 (Foreign Exchange) and 3 (Fund Accounting Central Pricing) only. The update keeps this state: every other row of `DIM_DOMAIN_REGISTRY` starts as a disabled domain and is enabled in the Admin panel when the chat is to offer it, see section 4.8.

When the application connects with an account other than the owner of the schema, grant that account `SELECT`, `INSERT`, `UPDATE` and `DELETE` on `DIM_BACKEND_SERVICE`, as for the other audit tables. The administration of the domains adds and deletes rows of `DIM_DOMAIN_REGISTRY`, so the account needs `INSERT` and `DELETE` on that table as well.

### 4.8 Domains

The domains are the rows of the table `DIM_DOMAIN_REGISTRY`. They are administered at run time in the section Domains of the Admin panel; no configuration file lists them.

| Action | Rule |
|---|---|
| Add domain | A name of at most 255 characters that no other domain has. The identifier is assigned by the database. A new domain is enabled unless the check box "Enabled" is cleared. |
| Edit | Changes the name and the state |
| Disable | Possible for every domain. The chat no longer offers the domain and a question to it is refused with a message. The prompt versions, the backend services and the events of the domain are kept, and the domain stays visible in the Admin panel and in the GPM view. |
| Enable | The chat offers the domain again |
| Delete | Possible only for a domain that has neither prompt versions nor prompts from users. The backend services registered for the domain are removed with it. A domain with prompts can only be disabled. |

The table of the section shows for every domain the state, the active prompt version, the time of the last prompt of a user and the backend services.

A new domain answers questions once a backend service is registered for it, see section 4.3. A domain with a SQL data service also needs a prompt version, added in the section Prompts; without one, the prompt built into the application is sent to AI Lab.

Requirements for the Oracle schema:

- `DOMAIN_ID` of `DIM_DOMAIN_REGISTRY` is an identity column, and its next value is higher than every identifier in the table. "Add domain" relies on it and stores no identifier of its own.
- The domain named by `api.fund-accounting.domainId` has a configuration and can therefore not be deleted.

The names shown in the chat are the values of `DOMAIN_DISPLAY_NAME`. Earlier versions showed fixed names for the domains 2 and 3; check the stored names after the first deployment of this version and correct them with "Edit" where needed.

The same operations are available through the API, see the [API reference](API.md), section 10.

## 5. Run on a workstation

### 5.1 Application server

```bash
./gradlew :backend:bootRun --args="--spring.profiles.active=local"
```

The task `:backend:bootRun` depends on `:frontend:copyToBackend`. The command therefore builds the frontend, copies it into the resources of the backend and starts the application server with the profile `local`, so that the user interface always matches the sources. Gradle skips the frontend build while the frontend sources are unchanged since the last build. The application is then available at `http://localhost:8080`.

In an IDE, run the class `MakerChatApplication` of the module `backend` with the active profile `local`. A start from an IDE does not build the frontend. It serves the user interface that `:frontend:copyToBackend` copied last into `backend/src/main/resources/static`, a directory that is excluded from version control. After every change of the frontend sources, for example after an update of the working copy, run `./gradlew :frontend:copyToBackend` before the start from the IDE. Otherwise the application server answers with the current API and an earlier user interface.

The profile `local` needs no further configuration and no other service:

| Aspect | Behaviour in the profile `local` |
|---|---|
| User | Every request is signed in as the user defined under `auth2.properties.userProfile`. The permissions listed there open the Admin panel and the GPM view. |
| Audit database | An H2 database in the memory of the process, created and filled with sample data at every start, see section 5.2 |
| AI Lab | The address of `application-local.yml`. It does not have to be reachable, see section 5.3. |
| Backend services | The services registered by the sample data, see section 5.2. None of them has to be running, see section 5.3. |

H2 is declared as a development dependency (`developmentOnly`). It is on the class path of `:backend:bootRun` and of an IDE, and it is not packaged into the WAR. The WAR is therefore started with a profile whose audit database is Oracle, and not with the profile `local` as delivered.

### 5.2 Sample data

The script `backend/src/main/resources/db/sample-data.sql` fills the embedded database with a history that can be explored in all three tabs.

| Data | Content |
|---|---|
| Domains | Foreign Exchange and Fund Accounting Central Pricing, each with an active prompt version. Foreign Exchange has a second version that is not active. Securities Lending is a disabled domain without prompts and without services; it can be enabled, renamed or deleted in the section Domains of the Admin panel. |
| Users | The user of the profile `local` and three further users |
| Conversations | 40 conversations with 47 questions from the last 13 days. 15 conversations in both domains belong to the user of the profile `local` and appear in the history of the Chat view. |
| Outcomes | Result tables, questions rejected by the model, a database error, questions without a prepared query, and questions that failed because the data services, AI Lab or IDF did not respond. Every answered or failed event names the backend service that was asked last. |
| Backend services | `KDB service` and `KDB service standby` (SQL data services of Foreign Exchange, ports 8082 and 8083) and `IDF service` (IDF service of Fund Accounting Central Pricing, port 8089), all on `localhost` with the health path `/actuator/health` |
| Reference data | The role mapping of the two domains and the reasons for negative feedback |

All dates of the script are relative to the moment of the start, so the history is recent at every start. The active prompt versions carry no text of their own, so a question that reaches AI Lab is sent with the prompt built into the application. Everything that is entered while the application server runs, including services and domains added, changed or removed in the Admin panel, is kept until it stops; the next start begins again with the sample data.

### 5.3 Services that are not running

The application server starts and stays in operation when a data service, IDF or AI Lab is not running. No replacement service and no separate configuration is used in that case.

| Situation | Behaviour |
|---|---|
| Start-up | The start-up does not wait for any of these services. The dictionary of sensitive terms is requested from the registered IDF services in the background, every 60 seconds until one of them answers. An IDF service that is registered later is used at the next attempt. |
| A question needs a service that does not respond | The next registered service of the domain is asked. When none responds, the question is answered with `<service> is not responding (<reason>).` for every service, for example `KDB service is not responding (Connection refused). KDB service standby is not responding (Connection refused).` The event is recorded as failed with this message. |
| A question in a domain without a registered service | The question is answered with `No backend service is registered for this domain. An administrator can add one in the Admin panel under Services.` |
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
| User interface | `http://localhost:8080/` | The Chat view with the two enabled domains and, in the profile `local`, the sample conversations in the history |
| Session | `http://localhost:8080/api/access` | The LAN ID of the user and the areas the user may open |
| API description | `http://localhost:8080/swagger-ui.html` | Swagger UI with the groups "Admin panel" and "GPM view" |
| Services | The section Services of the Admin tab | One row per registered backend service and one row each for AI Lab, the audit database and the dictionary of sensitive terms. The audit database is up and running; a service that is not running is shown as not responding. |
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
2. The log contains `[DB-DIAG]` lines that report every audit table as reachable, including `DIM_BACKEND_SERVICE`.
3. The user interface opens and shows the domains of the signed-in user.
4. The section Domains of the Admin panel lists the domains of the environment with the expected names. Foreign Exchange and Fund Accounting Central Pricing are enabled; enable every other domain that the chat is to offer, see section 4.8.
5. The section Services of the Admin panel lists the backend services of the environment. After the first deployment of this version, register them as described in section 4.3.
6. A question in the Chat view returns a result table.
7. The event of that question appears in the GPM view. Its details show all steps as successful, name the service that answered, and the trace identifier of the data service equals the request identifier of the event.
8. The section Services of the Admin panel shows every service, the audit database and the dictionary of sensitive terms as up and running, and the GPM view shows no notice about a service.

## 8. Operation

### 8.1 Health and status of the services

| Endpoint | Use |
|---|---|
| `/actuator/health/readiness` | Readiness probe of the Deployment |
| `/api/admin/services`, `/api/gpm/services` | Status of the services the application server calls, shown in the section Services of the Admin panel and in the notice of the GPM view. See the [API reference](API.md), section 8. |

The application server does not depend on the data services, on IDF or on AI Lab at start-up, and the readiness probe does not check them. Their status is determined on request:

| Row of the status | How it is determined |
|---|---|
| Backend service, one row for every registered service | `GET` on its health endpoint address, see section 4.3 |
| AI Lab | `GET` on the configured address of AI Lab |
| Audit database | A connection is opened and validated |
| DLP dictionary | Up once the dictionary of sensitive terms has been loaded from a registered IDF service |

A service is up and running when it answers with an HTTP status below 500 within `api.status-check-timeout`. Any such answer shows that the service is reached and able to answer, so a status such as 404 or 405 also counts; the status is shown with the row. A service is not responding when it cannot be reached, does not answer in time or answers with a status of 500 or above. The check sends no question and no SQL.

A check is made when the status is requested, and its result is reused for `api.status-check-reuse`. The user interface requests the status every time the GPM view reads the event list, when the section Services is opened and every 30 seconds while that section is shown. The time of the last response of a service is kept in memory since the start of the application server.

### 8.2 Logging

| Prefix or text | Meaning |
|---|---|
| `[DB-CONFIG]`, `[JPA-CONFIG]` | Database connection and persistence settings at start-up. Passwords are not logged. |
| `[DB-DIAG]` | Result of the check that every audit table is reachable |
| `[USER-INFO]` | Resolution of the signed-in user and of the user's domains |
| `[SERVICE-STATUS]` | A service changed between responding and not responding in the status check of section 8.1. One entry per change. |
| `DLP dictionary ...` | Loading of the dictionary of sensitive terms after the start: one warning when no IDF service responds or none is registered, one entry when the dictionary is loaded |
| `[SERVICE-REGISTRY]` | A backend service was registered, changed or removed, with its type, domain and REST endpoint address. The LAN ID of the administrator is stored with the registration in `DIM_BACKEND_SERVICE`. |
| `[DOMAINS]` | A domain was added, changed, disabled, enabled or deleted. A deletion names the backend services that were removed with the domain. |
| `liquibase` | Change sets applied at start-up when the changelog is switched on, section 4.7 |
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
| Wait for one backend service | 120 seconds | `api.data-service-timeout` |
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
| The user interface does not show a change of the frontend, for example a section of the Admin panel is missing, while the Swagger UI lists the operations of the current version | The application server was started from an IDE without `:frontend:copyToBackend` and serves the user interface of an earlier build, or the browser shows a stored page | Start the application server with `:backend:bootRun`, or run `./gradlew :frontend:copyToBackend` before the start from the IDE, and reload the page without the browser cache, section 5.1 |
| Start-up with the profile `local` fails with `Could not load JDBC driver class [org.h2.Driver]` | The WAR was started with the profile `local`. H2 is a development dependency and is not part of the WAR. | Start the application server with `:backend:bootRun` or from an IDE, section 5.1 |
| A question is answered with `<service> is not responding` | No service of the domain could be reached, answered in time or answered with a status other than HTTP 502, 503 or 504 | Open the section Services of the Admin panel for the reason and the time of the last response, then check the service and its addresses there, section 4.3 |
| A question is answered with `No backend service is registered for this domain` | No service is registered for the domain of the question, for example right after the first deployment of this version | Register the service in the Admin panel, section 4.3 |
| Every question fails and the log shows `ORA-00904` for `BACKEND_SERVICE_NAME`, or `[DB-DIAG]` reports `DIM_BACKEND_SERVICE` as missing | The database changelog has not been applied to the schema, or the account has no grant on the new table | Apply the changelog and grant the table, section 4.7 |
| The user information or the section Domains fails and the log shows `ORA-00904` for `DISABLED_TIMESTAMP` | The database changelog has not been applied completely | Apply the changelog, section 4.7 |
| A domain is missing in the Chat view | The domain is disabled, or it has no row in `DIM_DOMAIN_REGISTRY` | Enable or add the domain in the section Domains of the Admin panel, section 4.8, then reload the page |
| A question is answered with `This domain is disabled and takes no questions` | The domain was disabled after the page was loaded | Reload the page and choose another domain, or enable the domain, section 4.8 |
| "Add domain" fails with a database error | `DOMAIN_ID` is not an identity column, its next value is already in use, or the account has no `INSERT` on `DIM_DOMAIN_REGISTRY` | Correct the column or the grant, sections 4.7 and 4.8 |
| Deleting a domain is answered with HTTP 409 | The domain has prompt versions or prompts from users | Disable the domain instead |
| Adding or changing a service is answered with HTTP 409 | Another service already has the name | Choose another name |
| Adding or changing a service is answered with HTTP 400 | An address or the port does not follow the rules of section 4.3 | Correct the field named in the message |
| Start-up fails with `OIS auditPassword password is not initialized` | The password of the audit database account could not be read from the BBH password store | Check the entry `ois.entries.auditPassword` of the profile |
| `[DB-DIAG]` reports a missing table, or a request fails with `ORA-00942` | The audit tables are not in the configured schema, or the database account has no grant | Check `db.audit.defaultSchema` and the grants of the account |
| A question is answered with "something went wrong" and an event ID | The request could not be prepared, for example because the domain context of the user is not loaded | Reload the application so that the user information is read again, then open the event in the GPM view |
| Answers of a data service fail for large results | The answer exceeds 16 MB | Narrow the question, section 8.4 |
| The Admin or GPM tab is missing | The session of the user does not carry the permission | Check the permissions of the user in AdminLite and the two permission names, section 4.4 |
| A request that changes data is answered with HTTP 403 without a problem document | The CSRF token is missing | Send the header `X-XSRF-TOKEN`, section 8.3 |
