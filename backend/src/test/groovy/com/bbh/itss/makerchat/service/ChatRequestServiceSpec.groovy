//package com.bbh.itss.makerchat.service
//
//import com.bbh.itss.makerchat.dlp.DlpEngine
//import com.bbh.itss.makerchat.dlp.api.EntityType
//import com.bbh.itss.makerchat.dlp.detect.SensitiveDataDetector
//import com.bbh.itss.makerchat.dlp.detect.TargetSourceDetector
//import com.bbh.itss.makerchat.dlp.token.TokenStore
//import com.bbh.itss.makerchat.dlp.token.TokenizationDictionaryRegistry
//import com.bbh.itss.makerchat.dto.ChatRequest
//import com.bbh.itss.makerchat.service.api.ai_lab.AIService
//import com.bbh.itss.makerchat.service.api.idf.IDFSparqlService
//import com.bbh.itss.makerchat.utils.PromptMock
//import com.bbh.ta.platform.monitoring.splunk.SplunkLogger
//import spock.lang.Specification
//
//class ChatRequestServiceSpec extends Specification {
//
//    def chatAuditServiceMock = Mock(ChatAuditService)
//    def queryProxyServiceMock = Mock(IDFSparqlService)
//    def azureAIServiceMock = Mock(AIService)
//    def splunkLoggerMock = Mock(SplunkLogger)
//    def promptMock = Mock(PromptMock)
//    def tokenStore = Mock(TokenStore)
//
//    Set<String> wordsToSearch = Set.of("bloomberg evaluations")
//    List<SensitiveDataDetector> detectors = List.of(new TargetSourceDetector(EntityType.TARGET_SOURCE, new TokenizationDictionaryRegistry(wordsToSearch)))
//    def dlpEngine = new DlpEngine(tokenStore, detectors)
//
//    def chatRequestService = new ChatRequestService(chatAuditServiceMock, queryProxyServiceMock, azureAIServiceMock, splunkLoggerMock, promptMock, dlpEngine)
//
////    def "analyzeAndMaybeTokenize - should return processe"() {
////        when:
////        def result = chatRequestService.analyzeAndMaybeTokenize("What's the quantity of BLOOMBERG EVALUATIONS 4AM for every Target Source on 2025-01-30 ?", 1)
////
////        then:
////        1 * chatAuditServiceMock.recordChatAuditPostDlpMessage(_, _)
////        result != null
////        !Pattern.compile("bloomberg evaluations", Pattern.CASE_INSENSITIVE).matcher(result).find()
////        result.contains("TKN:TKN-")
////    }
//
//    def "validateRequest - should throw exception for null request"() {
//        when:
//        chatRequestService.invokeMethod("validateRequest", null)
//
//        then: 1
//        def exception = thrown(IllegalArgumentException)
//        exception.message == "ChatRequest and question must not be null or empty."
//    }
//
//    def "validateRequest - should throw exception for null request question"() {
//        given:
//        def chatRequest = new ChatRequest(null, 1, 2)
//
//        when:
//        chatRequestService.invokeMethod("validateRequest", chatRequest)
//
//        then:
//        def exception = thrown(IllegalArgumentException)
//        exception.message == "ChatRequest and question must not be null or empty."
//    }
//
//    def "validateRequest - should throw exception for a blank request question"() {
//        given:
//        def chatRequest = new ChatRequest("", 1, 2)
//
//        when:
//        chatRequestService.invokeMethod("validateRequest", chatRequest)
//
//        then:
//        def exception = thrown(IllegalArgumentException)
//        exception.message == "ChatRequest and question must not be null or empty."
//    }
//
//}
