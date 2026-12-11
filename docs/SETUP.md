# Installation and Deployment Guide

| | |
|---|---|
| **Document** | Installation and deployment guide |
| **Application** | `maker-chat-gui` (AIden) |
| **Applies to** | Version 1.0.0 |
| **Last updated** | 11 December 2026 |

## 1. Scope

This guide describes how to build, configure, run and deploy AIden, both inside the BBH network and on a workstation outside it. It is written for developers and for the engineers who operate the application. The structure of the two modules is described in the [backend guide](BACKEND.md) and the [frontend guide](FRONTEND.md), the REST API in the [API reference](API.md).

## 2. Prerequisites

| Requirement | Detail |
|---|---|
| Java | JDK 17. The sources are compiled at language level 17. |
| Gradle | The Gradle wrapper of the source repository (`./gradlew`), or a local Gradle 8 installation. |
| Node.js and npm | Node.js 20.19 or later and npm 10. The pipeline installs Node.js 20.19.5. |
| Chrome or Chromium | Only for the frontend unit tests. The environment variable `CHROME_BIN` must point to the binary. |
| Dependency repositories | Inside the BBH network: the BBH Nexus repository for Java libraries and Gradle plugins, and the BBH npm registry, which also serves the `@v6` packages. Outside the BBH network: Maven Central, the Gradle Plugin Portal and the public npm registry. |
| Audit database | Oracle schema with the tables listed in the [backend guide](BACKEND.md), section 7. Not needed outside the BBH network. |
| AI Lab | Endpoint and access token of the AI Lab workflow service. Not needed outside the BBH network. |
| Data services | One Maker-chat data service per database, for example Maker-chat Service KDB. Not needed outside the BBH network. |
| BBH single sign-on | Provided by the BBH platform libraries. Not needed outside the BBH network. |
| Container platform | OpenShift and the BBH Jenkins pipelines, for deployments to the R&D, QC and production environments. |

If a checkout does not contain the `gradle/wrapper` directory, `./gradlew` stops with `Could not find or load main class org.gradle.wrapper.GradleWrapperMain`. In that case use a local Gradle installation and replace `./gradlew` with `gradle` in the commands below.

The build outside the BBH network has been verified with Gradle 8.14.3, JDK 21 at language level 17, Node.js 22 and npm 10.

## 3. Build

The repository is one Gradle build with two modules. The module `frontend` wraps the npm and Angular commands in Gradle tasks; the module `backend` builds the application server and packages the built frontend into the WAR.

### 3.1 Gradle tasks

| Task | What it does |
|---|---|
| `:frontend:installNpmCIDeps` | Installs the frontend dependencies: `npm ci` when `frontend/package-lock.json` exists, `npm install` otherwise |
| `:frontend:buildAngular` | Production build of the Angular application into `frontend/dist` |
| `:frontend:testAngular` | Frontend unit tests in headless Chrome with coverage. The task is skipped when `CHROME_BIN` is not set. |
| `:frontend:copyToBackend` | Copies `frontend/dist` into `backend/src/main/resources/static`, from where the WAR serves it |
| `:backend:test` | Backend tests of all levels and the coverage report |
| `:backend:check` | `test` and the coverage requirement of 60%, see the [testing guide](TESTING.md) |
| `:backend:bootWar` | Builds the frontend, copies it to the backend and packages `backend/build/libs/makerchat.war` |
| `:backend:bootRun` | Starts the application server from the build directory |
| `publish` | Publishes the WAR to the artifact repository |
| `sonar` | Static analysis. The access token is read from the environment variable `SONAR_AUTH_TOKEN`. |

### 3.2 Inside the BBH network

```bash
./gradlew clean check                     # backend tests and coverage requirement
CHROME_BIN=<path-to-chrome> ./gradlew :frontend:testAngular
./gradlew :backend:bootWar                # frontend build and WAR
```

Dependencies and Gradle plugins are resolved from the BBH Nexus repository. npm must be configured for the BBH npm registry, because the `@v6` packages are published there only. The pipeline sets the registry through the environment variable `npm_config_registry`. The file `gradle.properties` contains the proxy settings of the BBH network for Gradle.

The `@v6` packages are declared as optional dependencies, so that the same `package.json` installs outside the BBH network. Inside the BBH network they are installed like every other dependency. If the registry does not serve them, the installation still succeeds and the Angular build then fails with unresolved `@v6` imports.

### 3.3 Outside the BBH network

Add the property `outsideBbh` to every command:

```bash
gradle -PoutsideBbh clean check
CHROME_BIN=<path-to-chrome> gradle -PoutsideBbh :frontend:testAngular
gradle -PoutsideBbh :backend:bootWar
```

With this property the build changes as follows. The application code, the REST API and the user interface are the same in both builds.

| Area | Inside the BBH network | With `-PoutsideBbh` |
|---|---|---|
| Java libraries and Gradle plugins | BBH Nexus repository | Maven Central and the Gradle Plugin Portal |
| Proxy | Proxy of the BBH network from `gradle.properties` | Proxy from the environment variables `HTTP_PROXY` and `HTTPS_PROXY`, or none |
| BBH platform libraries (single sign-on, monitoring, password store, data loss prevention) | Resolved from Nexus | Replaced by minimal stand-ins in `backend/src/outsideBbh/java` |
| Database driver at run time | Oracle | Oracle and H2 |
| Frontend installation | `npm ci` or `npm install` | `npm run install:local`: no lock file is written, and the scope `@v6` is pointed at a registry that does not exist, so that the names of BBH packages are never requested from the public registry |
| v6 component library | The `@v6` packages | Stand-ins in `frontend/local-v6`, selected by the Angular configuration `local`, see the [frontend guide](FRONTEND.md) |
| Frontend build and test | `ng build --configuration production`, `ng test` | `npm run build:local`, `npm run test:local` |
| Coverage measurement | All production classes | The stand-in classes are excluded |

A WAR built with `-PoutsideBbh` contains the stand-ins. It is meant for demonstration and development and must not be deployed to a BBH environment.

To apply the property permanently on a workstation, add the line `outsideBbh=true` to `~/.gradle/gradle.properties`.

### 3.4 Lock file of the frontend

`frontend/package-lock.json` records the registry every package was installed from, including the `@v6` packages. It must therefore be generated inside the BBH network, with `npm install` in the directory `frontend`, and committed, so that the pipelines install the same versions on every run. The build outside the BBH network never writes a lock file.

### 3.5 Version of the artifact

The version defaults to `1.0.0-SNAPSHOT`. The pipelines set it with `-PartifactVersion=<version>`.

### 3.6 Build results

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
| `local` | `application-local.yml` | Workstation inside the BBH network. Single sign-on is switched off (`auth2.noAuth`) and the user is taken from `auth2.properties.userProfile`. |
| `rd` | `application-rd.yml` | R&D environment |
| `qc` | `application-qc.yml` | QC environment |
| `prod` | `application-prod.yml` | Production |
| `outside` | `backend/src/outsideBbh/resources/application-outside.yml` | Workstation outside the BBH network, see section 5.1. Only available in a build with `-PoutsideBbh`. |
| `test` | `backend/src/test/resources/application-test.yml` | Automated tests |

### 4.2 Settings

| Property | Default | Description |
|---|---|---|
| `server.port` | `8080` | HTTP port |
| `db.audit.url`, `db.audit.username`, `db.audit.driverClassName` | per profile | Connection to the audit database |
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
| `api.data-service-timeout` | `120s` | Longest time the application server waits for a data service |
| `api.idf-service.*` | per profile | Address and retry settings of IDF |
| `api.fund-accounting.domainId` | per profile | Identifier of the Fund Accounting domain in the configuration tables |
| `war.data-table.messages-max-count` | `50` | Number of rows of a result that are sent to the browser |
| `access.admin-permission` | `admin` | Name of the permission that opens the Admin panel |
| `access.gpm-permission` | `gpm` | Name of the permission that opens the GPM view |
| `cors.allowedOrigins` | | Origin that may call the API from a browser on another host |
| `auth2.*` | per profile | Settings of the BBH single sign-on library |
| `apigee.client.*` | per profile | Client of the BBH entitlement API |
| `splunkConfig.*` | per profile | Settings of the BBH monitoring library |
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

A user holds the permissions granted by the BBH entitlement system for the product and the permissions stored for the user in the Admin panel. The names of the two permissions that open the restricted areas are configurable, see `access.admin-permission` and `access.gpm-permission` in section 4.2. The rules are described in the [backend guide](BACKEND.md), section 6.

### 4.5 Credentials

Credentials such as tokens, passwords and client secrets belong to the environment and not to the source repository.

- On a workstation, the application server reads a file named `.env` from the working directory at start-up. The file is excluded from version control. Every entry is a property, for example `api.ai-lab.token=<token>`.
- On OpenShift, provide credentials to the Deployment as environment variables from a Secret.
- The password of the audit database account is not configured as a property. It is read from the BBH password store through the entry `ois.entries.auditPassword`.

### 4.6 Audit database

The application server does not create or change database objects. The schema with the tables of the [backend guide](BACKEND.md), section 7, must exist before the first start. At start-up the application server checks that every table is reachable and writes the result to the log with the prefix `[DB-DIAG]`.

## 5. Run on a workstation

### 5.1 Outside the BBH network

```bash
gradle -PoutsideBbh :backend:bootRun
```

The command installs the frontend dependencies, builds the Angular application with the v6 stand-ins and starts the application server with the profile `outside` on `http://localhost:8080`. No BBH system is contacted:

| Component | Replacement in the profile `outside` |
|---|---|
| Audit database | H2 in memory. The tables are created from the entity classes at start-up and are lost when the application stops. |
| Reference and demonstration data | Two domains, prompt versions that are active, used by earlier requests or not yet used, role mappings, four users and 66 events of the last two weeks with every kind of outcome |
| Single sign-on | Every request is signed in as the user `LOCAL01` with the permissions `admin` and `gpm` |
| AI Lab | Local stand-in under `/outside/ai-lab` |
| Data service | Local stand-in under `/outside/kdb/query` |

The stand-ins answer by key words in the question, so that every path of the request flow can be shown:

| Question contains | Outcome |
|---|---|
| `outage` | AI Lab is unavailable |
| `delete` | The model rejects the question as a data modification |
| `desk` | The data service reports a database error |
| anything else | A result table with FX volumes |

Settings for the local run are passed with `--args`:

```bash
gradle -PoutsideBbh :backend:bootRun --args='--auth2.properties.userProfile.productPermissions=gpm --outside.latency.ai-lab=0ms'
```

| Property | Default | Description |
|---|---|---|
| `auth2.properties.userProfile.webId` | `LOCAL01` | LAN ID of the local user |
| `auth2.properties.userProfile.productPermissions` | `admin,gpm` | Permissions of the local user. With `gpm` only, the Admin tab is hidden; with an empty value only the Chat tab remains. |
| `outside.latency.ai-lab` | `700ms` | Delay of the AI Lab stand-in, so that the timings in the GPM view resemble real requests |
| `outside.latency.data-service` | `80ms` | Delay of the data service stand-in |

The WAR of a build with `-PoutsideBbh` starts the same set-up without Gradle:

```bash
java -jar backend/build/libs/makerchat.war --spring.profiles.active=outside
```

### 5.2 Frontend development server

For work on the user interface, start the application server as in section 5.1 or 5.3 and the Angular development server next to it. The development server reloads on every change and forwards requests under `/api` to `http://localhost:8080`.

```bash
cd frontend
npm run start:local     # outside the BBH network, with the v6 stand-ins
npm run start:proxy     # inside the BBH network, with the @v6 packages
```

The user interface is then available at `http://localhost:4200`.

### 5.3 Inside the BBH network

```bash
./gradlew :backend:bootWar
java -jar backend/build/libs/makerchat.war --spring.profiles.active=local
```

The profile `local` connects to the audit database, AI Lab and the data services configured in `application-local.yml` and signs every request in as the user defined under `auth2.properties.userProfile`.

### 5.4 Verify the start

| Check | Address | Expected result |
|---|---|---|
| User interface | `http://localhost:8080/` | The Chat view with the domains of the user |
| Session | `http://localhost:8080/api/access` | The LAN ID of the user and the areas the user may open |
| API description | `http://localhost:8080/swagger-ui.html` | Swagger UI with the groups "Admin panel" and "GPM view" |
| Request flow | Ask a question in the Chat view, then open the GPM tab | The event appears at the top of the table; its details show the communication path with timings |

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

## 8. Operation

### 8.1 Health

| Endpoint | Use |
|---|---|
| `/actuator/health/readiness` | Readiness probe of the Deployment |

A build made with `-PoutsideBbh` does not include the Actuator endpoints. Use the checks of section 5.4 there.

### 8.2 Logging

| Prefix or text | Meaning |
|---|---|
| `[DB-CONFIG]`, `[JPA-CONFIG]` | Database connection and persistence settings at start-up. Passwords are not logged. |
| `[DB-DIAG]` | Result of the check that every audit table is reachable |
| `[USER-INFO]` | Resolution of the signed-in user and of the user's domains |
| `... for Event ID: <id>` | Progress and failures of one request. The event ID is the key of the event in the GPM view. |

The log contains the full text of questions and of generated SQL. Handle the log with the same care as the data the statements refer to. Inside the BBH network the BBH monitoring library forwards selected entries to Splunk.

### 8.3 Security

- Every request requires an authenticated session of the BBH single sign-on.
- Requests that change data must carry the CSRF token: the value of the cookie `XSRF-TOKEN` in the header `X-XSRF-TOKEN`. The Angular application does this automatically.
- The session cookie is restricted to same-site requests.
- The Admin panel, the GPM view and the chat functions are protected by permission, see the [backend guide](BACKEND.md), section 6.
- Swagger UI and the OpenAPI document are served in every environment. They can be switched off with the two `springdoc` properties of section 4.2.

### 8.4 Limits

| Limit | Value | Setting |
|---|---|---|
| Wait for AI Lab | 120 seconds | `api.ai-lab.timeoutSeconds` |
| Wait for a data service | 120 seconds | `api.data-service-timeout` |
| Size of one answer of a data service | 16 MB | Fixed in `WebClientConfig` |
| Rows of a result sent to the browser | 50 | `war.data-table.messages-max-count` |
| Rows of a result shown in the event details of the GPM view | 50 | Fixed in `EventLogService` |
| Events considered by one metrics request | The 100,000 most recent events of the period | Fixed in `EventLogService` |

An export to CSV or Excel contains all rows of a result.

## 9. Troubleshooting

| Symptom | Cause | Action |
|---|---|---|
| Build cannot resolve plugins or dependencies outside the BBH network | The BBH Nexus repository is not reachable | Build with `-PoutsideBbh`, section 3.3 |
| `./gradlew` stops with `GradleWrapperMain` not found | The checkout has no `gradle/wrapper` directory | Use a local Gradle installation, section 2 |
| Angular build fails with `Cannot find module '@v6/...'` inside the BBH network | npm is not configured for the BBH npm registry, so the optional `@v6` packages were skipped | Configure the registry and install again, section 3.2 |
| `:frontend:testAngular` prints `Skipping testAngular: CHROME_BIN not set or not found` | No browser for the unit tests | Set `CHROME_BIN` to a Chrome or Chromium binary |
| Start-up fails with `OIS auditPassword password is not initialized` | The password of the audit database account could not be read from the BBH password store | Check the entry `ois.entries.auditPassword` of the profile |
| `[DB-DIAG]` reports a missing table, or a request fails with `ORA-00942` | The audit tables are not in the configured schema, or the database account has no grant | Check `db.audit.defaultSchema` and the grants of the account |
| A question is answered with "something went wrong" and an event ID | The request could not be prepared, for example because the domain context of the user is not loaded | Reload the application so that the user information is read again, then open the event in the GPM view |
| Answers of a data service fail for large results | The answer exceeds 16 MB | Narrow the question, section 8.4 |
| The Admin or GPM tab is missing | The user lacks the permission, or the user is disabled | Check the permissions of the user, section 4.4 |
| A request that changes data is answered with HTTP 403 without a problem document | The CSRF token is missing | Send the header `X-XSRF-TOKEN`, section 8.3 |
