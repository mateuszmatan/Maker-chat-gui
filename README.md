# MakerChat System 
[![Quality Gate Status](https://tools.bbh.com/sonar/api/project_badges/measure?project=Maker-Chat-GUI&metric=alert_status&token=sqb_cb4028b4c9bd52da2265e9f5c3611a57f54ed1ec)](https://tools.bbh.com/sonar/dashboard?id=Maker-Chat-GUI) 
[![Security Rating](https://tools.bbh.com/sonar/api/project_badges/measure?project=Maker-Chat-GUI&metric=security_rating&token=sqb_cb4028b4c9bd52da2265e9f5c3611a57f54ed1ec)](https://tools.bbh.com/sonar/dashboard?id=Maker-Chat-GUI)


This repository contains two integrated modules that together form the MakerChat system:

## Module 1: GUI + Azure AI Backend (WAR)

This module is a Spring Boot + Angular application packaged as a WAR file. It provides a web-based chat interface that allows users to ask questions in natural language. The backend communicates with Azure OpenAI to translate questions into SPARQL queries.

### Features
- Angular frontend with chat interface
- Java backend with REST API
- Azure OpenAI integration
- SPARQL generation
- Proxy to Ontop SPARQL endpoint

### Structure
- `frontend/`: Angular 17+ application
- `backend/`: Spring Boot 3.5.7 application
- `build.gradle`: Multi-module build configuration

### Build Instructions
```bash
./gradlew :backend:bootWar
```

## Module 2: SPARQL Endpoint (JAR)

This module is a standalone Spring Boot application packaged as a JAR. It exposes a SPARQL endpoint that uses Ontop to translate SPARQL queries into SQL and execute them via Dremio.

### Features
- Ontop integration
- Dremio JDBC connector
- SPARQL to SQL translation
- REST endpoint `/sparql`

### Structure
- `src/main/java/com/bbh/itss/sparqlendpoint/`
- `application.yaml`: Ontology and mapping configuration

### Build Instructions
```bash
./gradlew bootJar
```

## Integration Flow
1. User submits question via Angular chat.
2. Java backend sends question to Azure OpenAI.
3. Azure AI returns SPARQL query.
4. Backend forwards SPARQL to Ontop endpoint.
5. Ontop translates SPARQL to SQL and queries Dremio.
6. Result is returned to frontend and displayed.

## Deployment
- WAR deployed to Tomcat (GUI + Azure AI)
- JAR deployed to separate server (SPARQL endpoint)

## Authors
- BBH ITSS Team

## License
Proprietary


## 📊 Architecture Diagram (PlantUML)

```
@startuml

skinparam componentStyle rectangle
skinparam shadowing false
skinparam defaultTextAlignment center

package "MakerChat WAR" {
  [Angular Frontend] --> [Java Backend]
  [Java Backend] --> [Azure OpenAI]
  [Java Backend] --> [Ontop SPARQL Proxy]
}

package "SPARQL Endpoint JAR" {
  [Ontop SPARQL Proxy] --> [Ontop Engine]
  [Ontop Engine] --> [Dremio SQL]
}

note right of [Angular Frontend]
User enters question
@end note

note right of [Azure OpenAI]
Returns SPARQL query
@end note

note right of [Dremio SQL]
Returns SQL result
@end note

@enduml

```