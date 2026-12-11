package com.bbh.itss.makerchat.validator

import spock.lang.Specification
import spock.lang.Unroll

class QueryValidatorSpec extends Specification {

    @Unroll
    def "validatePrompt - should return expectedResult"() {

        expect:
        QueryValidator.isQueryValid(query as String) == expectedResult

        where:
        query                          | expectedResult
        "SELECT ?s WHERE { ?s ?p ?o }" | true
        "delete ?s WHERE { ?s ?p ?o }" | false
        "DELETE ?s WHERE { ?s ?p ?o }" | false
        "dEleTe ?s WHERE { ?s ?p ?o }" | false
        "insert ?s WHERE { ?s ?p ?o }" | false
        "INSERT ?s WHERE { ?s ?p ?o }" | false
        "iNseRt ?s WHERE { ?s ?p ?o }" | false
        "update ?s WHERE { ?s ?p ?o }" | false
        "UPDATE ?s WHERE { ?s ?p ?o }" | false
        "UpdATe ?s WHERE { ?s ?p ?o }" | false
        "drop ?s WHERE { ?s ?p ?o }"   | false
        "DROP ?s WHERE { ?s ?p ?o }"   | false
        "dRoP ?s WHERE { ?s ?p ?o }"   | false
        "alter ?s WHERE { ?s ?p ?o }"  | false
        "ALTER ?s WHERE { ?s ?p ?o }"  | false
        "ALteR ?s WHERE { ?s ?p ?o }"  | false
        "merge ?s WHERE { ?s ?p ?o }"  | false
        "MERGE ?s WHERE { ?s ?p ?o }"  | false
        "MerGE ?s WHERE { ?s ?p ?o }"  | false

    }

}
