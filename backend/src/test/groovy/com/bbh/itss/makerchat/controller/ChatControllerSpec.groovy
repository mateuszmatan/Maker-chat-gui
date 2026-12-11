package com.bbh.itss.makerchat.controller

import com.bbh.itss.makerchat.dlp.DlpEngine
import com.bbh.itss.makerchat.dto.ChatRequest
import com.bbh.itss.makerchat.dto.ChatResponse
import com.bbh.itss.makerchat.entity.Event
import com.bbh.itss.makerchat.service.ChatAuditService
import com.bbh.itss.makerchat.service.ChatRequestService
import com.bbh.itss.makerchat.service.api.ai_lab.AIService
import com.bbh.itss.makerchat.service.api.idf.IDFSparqlService
import com.bbh.itss.makerchat.utils.PromptMock
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger

class ChatControllerSpec /*extends Specification*/ {

    def azureAIService = Mock(AIService)
    def sparqlProxyService = Mock(IDFSparqlService)
    def chatAuditService = Mock(ChatAuditService)
    def splunkLogger = Mock(SplunkLogger)
    def promptMock = Mock(PromptMock)
    def dlpEngineMock = Mock(DlpEngine)

    def chatRequestService = new ChatRequestService(chatAuditService, sparqlProxyService, azureAIService, splunkLogger, promptMock, dlpEngineMock)
    def controller = new ChatController(chatRequestService)

    def "should process chat request and return ChatResponse"() {
        given: "A chat request"
        def question = "What is the NAV of Fund X?"
        def request = new ChatRequest(question, null)

        and: "Mocked service responses"
        def event = new Event(eventId: 123L)
        def sparqlQuery = "SELECT * WHERE { ?s ?p ?o }"
        def queryResult = "NAV is 100"

        chatAuditService.recordChatAuditInitEntry(request) >> event
        azureAIService.translateToSPARQL(question) >> sparqlQuery
        sparqlProxyService.querySql(sparqlQuery) >> queryResult

        when: "chat() is called"
        ChatResponse response = controller.chat(request)

        then: "The response contains expected SPARQL and dataTable"
        response.sparql == sparqlQuery
        response.dataTable == queryResult

        and: "Audit service methods are called in sequence"
        1 * chatAuditService.recordChatAuditInitEntry(request) >> event
        1 * chatAuditService.recordChatAuditResponseFromLLM(event.getEventId(), sparqlQuery)
        1 * chatAuditService.recordChatAuditResult(event.getEventId(), queryResult)

        and: "AzureAIService and SPARQLProxyService are called"
        1 * azureAIService.translateToSPARQL(question) >> sparqlQuery
        1 * sparqlProxyService.querySql(sparqlQuery) >> queryResult

        and: "No other interactions"
//        0 * _
    }

    def "should process chat request, not pass validation and return ChatResponse"() {
        given: "A chat request"
        def question = "very threatening question that can produce sparql that would change or delete data?"
        def request = new ChatRequest(question, null)

        and: "Mocked service responses"
        def event = new Event(eventId: 123L)

        chatAuditService.recordChatAuditInitEntry(request) >> event
        azureAIService.translateToSPARQL(question) >> sparql

        when: "chat() is called"
        ChatResponse response = controller.chat(request)

        then: "The response contains expected SPARQL and dataTable"
        response.dataTable == "Couldn't make a sparql call with UPDATE/INSERT/DELETE/DROP. Please use SELECT only"
        response.sparql == sparql

        where:
        sparql << [
                "delete ?s WHERE { ?s ?p ?o }",
                "DELETE ?s WHERE { ?s ?p ?o }",
                "dEleTe ?s WHERE { ?s ?p ?o }",
                "insert ?s WHERE { ?s ?p ?o }",
                "INSERT ?s WHERE { ?s ?p ?o }",
                "iNseRt ?s WHERE { ?s ?p ?o }",
                "update ?s WHERE { ?s ?p ?o }",
                "UPDATE ?s WHERE { ?s ?p ?o }",
                "UpdATe ?s WHERE { ?s ?p ?o }",
                "drop ?s WHERE { ?s ?p ?o }",
                "DROP ?s WHERE { ?s ?p ?o }",
                "dROp ?s WHERE { ?s ?p ?o }",
                "alter ?s WHERE { ?s ?p ?o }",
                "ALTER ?s WHERE { ?s ?p ?o }",
                "alTeR ?s WHERE { ?s ?p ?o }",
                "merge ?s WHERE { ?s ?p ?o }",
                "MERGE ?s WHERE { ?s ?p ?o }",
                "meRGe ?s WHERE { ?s ?p ?o }"
        ]

//        0 * _
    }

}

