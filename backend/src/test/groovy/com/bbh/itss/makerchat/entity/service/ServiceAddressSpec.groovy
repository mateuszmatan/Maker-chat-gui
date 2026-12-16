package com.bbh.itss.makerchat.entity.service

import spock.lang.Specification
import spock.lang.Unroll

class ServiceAddressSpec extends Specification {

    @Unroll
    def "the REST endpoint #endpoint on port #port is called at #called"() {
        expect:
        ServiceAddress.withPort(endpoint, port) == called

        where:
        endpoint                                 | port || called
        "http://kdb-service/api/kdb/query"       | 8082 || "http://kdb-service:8082/api/kdb/query"
        " http://kdb-service:8082/api/kdb/query" | 8082 || "http://kdb-service:8082/api/kdb/query"
        "https://idf/api/query?format=json"      | 443  || "https://idf:443/api/query?format=json"
    }

    @Unroll
    def "the health endpoint #health of #endpoint on port #port is #checked"() {
        expect:
        ServiceAddress.health(endpoint, health, port) == checked

        where:
        endpoint                           | health                                  | port || checked
        "http://kdb-service/api/kdb/query" | "/actuator/health"                      | 8082 || "http://kdb-service:8082/actuator/health"
        "http://kdb-service/api/kdb/query" | " /health?full=false"                   | 8082 || "http://kdb-service:8082/health?full=false"
        "http://kdb-service/api/kdb/query" | "http://kdb-service/actuator/health"    | 8082 || "http://kdb-service:8082/actuator/health"
        "http://kdb-service/api/kdb/query" | "http://kdb-service:9090/manage/health" | 8082 || "http://kdb-service:9090/manage/health"
        "http://kdb-service/api/kdb/query" | "https://status-board/kdb"              | 8082 || "https://status-board:8082/kdb"
    }

    def "the origin keeps the scheme, the host and the port and drops the path, the query and the fragment"() {
        expect:
        ServiceAddress.origin("https://idf-service/api/query?x=1#top", 8443) == "https://idf-service:8443"
    }

    @Unroll
    def "#address #described"() {
        expect:
        ServiceAddress.problem(address) == Optional.ofNullable(problem)

        where:
        address                                 | problem
        "http://kdb-service/api/kdb/query"      | null
        "HTTPS://kdb-service:8082/api"          | null
        "http://kdb service/api"                | "is not a valid address"
        "ftp://kdb-service/api"                 | "must start with http:// or https://"
        "kdb-service/api"                       | "must start with http:// or https://"
        "http:///api"                           | "must name a host"
        "http://reader:hidden@kdb-service/api"  | "must not contain a user name or password"
        "http://kdb-service/api#part"           | "must not contain a fragment"

        described = problem == null ? "is a valid address" : problem
    }

    @Unroll
    def "#address names the port #port"() {
        expect:
        ServiceAddress.portOf(address) == Optional.ofNullable(port)

        where:
        address                       | port
        "http://kdb-service:8082/api" | 8082
        "http://kdb-service/api"      | null
        "http://kdb service:8082/api" | null
    }

    @Unroll
    def "#address is a path: #path"() {
        expect:
        ServiceAddress.isPath(address) == path

        where:
        address             | path
        "/actuator/health"  | true
        "//kdb-service/x"   | false
        "http://kdb/health" | false
    }

    def "a registered service calls its endpoint, checks its health and reads other paths at its origin, each on its port"() {
        given:
        def service = new BackendService(name: "IDF service", type: BackendServiceType.IDF, domainId: 3L,
                endpointUrl: "http://idf-service/api/query", healthUrl: "/actuator/health", port: 8089)

        expect:
        service.endpoint() == "http://idf-service:8089/api/query"
        service.health() == "http://idf-service:8089/actuator/health"
        service.origin() == "http://idf-service:8089"
    }
}
