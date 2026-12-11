package com.bbh.itss.makerchat.service;

import static com.bbh.itss.makerchat.dto.results.ChatResultCode.ERROR;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.INVALID_QUERY;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.REJECT_AT_LLM_INVALID_DATE_RANGE;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.REJECT_AT_LLM_NO_DATA_MUTATION;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.REJECT_AT_LLM_OUT_OF_SCOPE;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.UNKNOWN;
import static com.bbh.itss.makerchat.utils.ErrorMessages.abbreviate;
import static com.bbh.itss.makerchat.utils.ErrorMessages.rootMessage;
import static java.time.LocalDateTime.now;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import com.bbh.itss.makerchat.config.BackendProperties;
import com.bbh.itss.makerchat.config.BackendProperties.Backend;
import com.bbh.itss.makerchat.dto.ChatRequest;
import com.bbh.itss.makerchat.dto.ChatResponse;
import com.bbh.itss.makerchat.dto.DataTableDetails;
import com.bbh.itss.makerchat.dto.DataTableResponseDto;
import com.bbh.itss.makerchat.dto.results.ChatResultCode;
import com.bbh.itss.makerchat.entity.Event;
import com.bbh.itss.makerchat.monitoring.splunk.LogData;
import com.bbh.itss.makerchat.repository.DomainRegistryRepository;
import com.bbh.itss.makerchat.service.api.ai_lab.AIService;
import com.bbh.itss.makerchat.service.api.idf.IDFSparqlService;
import com.bbh.itss.makerchat.service.api.kdb.KDBSqlService;
import com.bbh.itss.makerchat.service.api.kdb.dto.KdbResponse;
import com.bbh.itss.makerchat.service.exception.AiLabException;
import com.bbh.itss.makerchat.service.exception.KdbQueryException;
import com.bbh.itss.makerchat.service.exception.ServiceUnavailableException;
import com.bbh.itss.makerchat.utils.PromptMock;
import com.bbh.itss.makerchat.validator.KdbSqlValidator;
import com.bbh.itss.makerchat.validator.QueryValidator;
import com.bbh.ta.platform.monitoring.splunk.SplunkEntry;
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatRequestService {

    private final ChatAuditService chatAuditService;
    private final UserDomainContextService userDomainContextService;
    private final UserService userService;


    private final PromptMock promptMock;
    private final IDFSparqlService idfSparqlService;

    private final KDBSqlService kdbSqlService;

    private final DomainRegistryRepository domainRegistryRepository;
    private final AIService aiService;
    private final BackendProperties backends;

    private final SplunkLogger splunkLogger;

    @Value("${war.data-table.messages-max-count}")
    private int dataTableMessagesMaxCount;

    public ChatResponse processChatRequest(ChatRequest request) {
        validateRequest(request);
        Event event = chatAuditService.recordChatAuditInitEntry(request);
        String question = request.question();
        Long domainId = request.domainId();

        try {
            // one data service per database (kdb, oracle, ...): the domain decides which one answers
            Optional<Backend> backend = backends.forDomain(domainId);
            if (backend.isPresent()) {
                try {
                    return handleKdbRequest(question, event, domainId, backend.get());
                } finally {
                    auditStages(event);
                }
            } else if (domainId == 3L) {
                // --------------------------- Fund Accounting - IDF ---------------------------
                if (promptMock.getPromptsPerCurrentEnv().containsKey(question)) {
                    String sparqlMock = promptMock.getPromptsPerCurrentEnv().get(request.question());

                    chatAuditService.recordChatAuditResponseFromLLM(event.getEventId(), sparqlMock);

                    if (QueryValidator.isQueryValid(sparqlMock)) {
                        chatAuditService.recordChatAuditFinalSparql(event.getEventId(), sparqlMock);
                        List<Map<String, String>> resultDataTable = idfSparqlService.querySparql(sparqlMock);
                        chatAuditService.recordChatAuditResult(event.getEventId(), resultDataTable);
                        log.info("Returning chat response for Event ID: {}", event.getEventId());
                        splunkLogger.it(SplunkEntry.take(new LogData().setMessage(
                                String.format("Returning chat response for Event ID: %s", event.getEventId()))));

                        return new ChatResponse(getDataTableResponse(event.getEventId(), List.of(), resultDataTable),
                                null, event.getChatGroup().getGroupId(), event.getEventId(), null, null);
                    } else {
                        chatAuditService.recordChatAuditResult(event.getEventId(), INVALID_QUERY.getResult());
                        return new ChatResponse(null, INVALID_QUERY.getResult(),
                                event.getChatGroup().getGroupId(), event.getEventId(), null, null);
                    }
                } else {
                    chatAuditService.recordChatAuditResult(event.getEventId(), UNKNOWN.getResult());
                    return new ChatResponse(null, UNKNOWN.getResult(),
                            event.getChatGroup().getGroupId(), event.getEventId(), null, null);
                }
                // --------------------------- Fund Accounting - IDF ---------------------------
            } else {
                // --------------------------- UNKNOWN DOMAIN ---------------------------
                chatAuditService.recordChatAuditResult(event.getEventId(), UNKNOWN.getResult());
                return new ChatResponse(null, UNKNOWN.getResult(),
                        event.getChatGroup().getGroupId(), event.getEventId(), null, null);
                // --------------------------- UNKNOWN DOMAIN ---------------------------
            }
        } catch (ServiceUnavailableException e) {
            log.error("Service unavailable error:", e);
            splunkLogger.it(SplunkEntry.take(new LogData().setMessage(String.format("Service unavailable error: %s", e))));
            chatAuditService.recordChatAuditResult(event.getEventId(), e.getMessage());
            return new ChatResponse(null, e.getMessage(),
                    event.getChatGroup().getGroupId(), event.getEventId(), null, null);
        } catch (Exception e) {
            log.error("Error processing chat request.", e);
            splunkLogger.it(SplunkEntry.take(new LogData().setMessage(String.format("Error processing chat request: %s", e))));
            // the event id lets support find the full stacktrace in the logs
            String userMessage = ERROR.getResult() + " (reference: Event ID " + event.getEventId() + ")";
            chatAuditService.recordChatAuditResult(event.getEventId(), userMessage);
            return new ChatResponse(null, userMessage,
                    event.getChatGroup().getGroupId(), event.getEventId(), null, null);
        }
    }

    @NotNull
    private ChatResponse handleKdbRequest(String question, Event event, Long domainId, Backend backend) {
        // --------------------------- SQL data service (KDB, Oracle, ...) ---------------------------
        log.info("Started processing chat request for {} prompt: {}", backend.getLabel(), question);

        event.setActiveConfigVersion(domainRegistryRepository.findByDomainId(domainId).getActiveConfigVersion());
        String currentLanId = userService.findOrCreateUserProfile().getUserLanId();
        event.setUserDomainMapId(userDomainContextService.getContextByLanId(currentLanId).mapId());
        event.setRequestToLLMTimestamp(now());

        Long eventId = event.getEventId();
        Long groupId = event.getChatGroup().getGroupId();

        // ---- Step 1: SQL generation (AI service) ----
        String response;
        try {
            response = aiService.translatePromptToQuery(question, domainId);
        } catch (AiLabException e) {
            log.error("SQL generation failed for Event ID: {} [{}]: {}", eventId, e.getReason(), e.getMessage());
            splunkLogger.it(SplunkEntry.take(new LogData().setMessage(
                    String.format("SQL generation failed for Event ID: %s [%s]: %s", eventId, e.getReason(), e.getMessage()))));
            String userMessage = ChatResultCode.ERROR_FROM_AI.getResult() + ": " + e.getUserMessage();
            auditResult(eventId, userMessage);
            return new ChatResponse(null, userMessage, groupId, eventId, null, null);
        }
        log.info("Received response from LLM: {}", response);

        // LLM returned a rejection code (or nothing) instead of SQL
        if (response == null || !response.toLowerCase().contains("select")) {
            String raw = response == null ? "" : response;
            ChatResultCode code = mapLLMRejectionCodeToError(raw);
            String errorResponseToDisplay = code.getResult();
            if (code == ERROR) {
                // neither SQL nor a known rejection code: tell the user what actually came back
                errorResponseToDisplay = ChatResultCode.ERROR_FROM_AI.getResult()
                        + ": the AI service did not return a SQL query"
                        + (raw.isBlank() ? " (empty response)." : " (response: " + abbreviate(raw) + ").");
                log.warn("Unexpected LLM response for Event ID: {}: {}", eventId, abbreviate(raw));
            }
            event.setResponseMessage(errorResponseToDisplay);
            event.setResponseTimestamp(now());
            auditLlmResponse(eventId, response);
            auditResult(eventId, errorResponseToDisplay);
            return new ChatResponse(null, errorResponseToDisplay, groupId, eventId, null, null);
        }

        // Audit save is done outside the KDB try block so an audit problem is not reported as a KDB error
        auditLlmResponse(eventId, response);
        event.setResponseMessage(response);
        event.setResponseTimestamp(now());

        // ---- Step 2: pre-flight check: don't send obviously broken SQL to KDB, but still show it to the user ----
        Optional<String> invalidReason = KdbSqlValidator.validate(response);
        if (invalidReason.isPresent()) {
            String userMessage = "The generated SQL was not sent to KDB. " + invalidReason.get();
            log.warn("Generated SQL rejected before KDB execution for Event ID: {}, reason: {}, SQL: {}",
                    eventId, invalidReason.get(), response);
            splunkLogger.it(SplunkEntry.take(new LogData().setMessage(
                    String.format("Generated SQL rejected for Event ID: %s - %s", eventId, invalidReason.get()))));
            auditResult(eventId, userMessage);
            return new ChatResponse(null, userMessage, groupId, eventId, response, null);
        }

        // ---- Step 3: KDB execution. Whatever happens here, the generated SQL is returned to the user ----
        KdbResponse kdbResponse;
        try {
            event.setSqlExecutionTimestamp(now());
            kdbResponse = kdbSqlService.querySql(backend.getUrl(), response, event.getRequestId());
            event.setSqlResponseTimestamp(now());
            if (kdbResponse != null) {
                event.setSqlExecuted(kdbResponse.getExecutedSql());
            }
        } catch (KdbQueryException e) {
            log.error("kdb error for Event ID: {}, HTTP {}, generated SQL: {}, kdb error: {}",
                    eventId, e.getHttpStatus(), response, e.getKdbError(), e);
            return kdbFailure(eventId, groupId, response, e.getKdbSql(), e.getKdbError());
        } catch (ServiceUnavailableException e) {
            log.error("KDB service unavailable for Event ID: {}, generated SQL: {}", eventId, response, e);
            return kdbFailure(eventId, groupId, response, null, e.getMessage());
        } catch (Exception e) {
            log.error("kdb error for Event ID: {}, generated SQL: {}", eventId, response, e);
            return kdbFailure(eventId, groupId, response, null, describeUnexpectedKdbFailure(e));
        }

        if (kdbResponse == null) {
            log.error("KDB service returned an empty response for Event ID: {}, generated SQL: {}", eventId, response);
            return kdbFailure(eventId, groupId, response, null, "KDB service returned an empty response");
        }

        // Audit problems must not turn a successful KDB answer into an error
        auditResult(eventId, kdbResponse);
        log.info("Returning chat response for Event ID: {}", eventId);
        splunkLogger.it(SplunkEntry.take(new LogData().setMessage(
                String.format("Returning chat response for Event ID: %s", eventId))));
        return new ChatResponse(
                getDataTableResponse(eventId, kdbResponse.getColumns(), kdbResponse.getDataTable()),
                null,
                groupId,
                eventId,
                kdbResponse.getExecutedSql(),
                kdbResponse.getExecutedKdbSql());
        // --------------------------- FX - KDB ---------------------------
    }

    /**
     * Builds the response for a failed KDB execution: the user sees WHY it failed
     * and still receives the generated SQL (and the q call when KDB reported it) for monitoring.
     */
    private ChatResponse kdbFailure(Long eventId, Long groupId, String sql, String kdbSql, String detail) {
        splunkLogger.it(SplunkEntry.take(new LogData().setMessage(
                String.format("kdb error for Event ID: %s - %s, generated SQL: %s", eventId, detail, sql))));
        String userMessage = ChatResultCode.ERROR_FROM_KDB.getResult()
                + (detail != null && !detail.isBlank() ? ": " + detail : "");
        auditResult(eventId, userMessage);
        return new ChatResponse(null, userMessage, groupId, eventId, sql, kdbSql);
    }

    private static String describeUnexpectedKdbFailure(Exception e) {
        if (e instanceof WebClientRequestException) {
            return "KDB service could not be reached (" + rootMessage(e) + ")";
        }
        return rootMessage(e);
    }

    private void auditResult(Long eventId, Object result) {
        try {
            chatAuditService.recordChatAuditResult(eventId, result);
        } catch (Exception e) {
            log.error("Failed to audit result for Event ID: {}", eventId, e);
        }
    }

    /** Stage timestamps are set on the in-memory event; without this the GPM view has no time spent per stage. */
    private void auditStages(Event event) {
        try {
            chatAuditService.recordChatAuditStages(event);
        } catch (Exception e) {
            log.error("Failed to audit stage timings for Event ID: {}", event.getEventId(), e);
        }
    }

    private void auditLlmResponse(Long eventId, String response) {
        try {
            chatAuditService.recordChatAuditResponseFromLLM(eventId, response);
        } catch (Exception e) {
            log.error("Failed to audit LLM response for Event ID: {}", eventId, e);
        }
    }

    private DataTableResponseDto getDataTableResponse(long eventId, List<String> columns, List<Map<String, String>> resultDataTable) {
        List<String> safeColumns = columns == null ? List.of() : columns;
        List<Map<String, String>> safeRows = resultDataTable == null ? List.of() : resultDataTable;

        long totalCount = safeRows.size();
        List<Map<String, String>> limitedRows = safeRows.stream().limit(dataTableMessagesMaxCount).toList();
        long actualCount = limitedRows.size();
        DataTableDetails dataTableDetails = new DataTableDetails(eventId, safeColumns, limitedRows);

        return new DataTableResponseDto(dataTableDetails, totalCount, actualCount);
    }

    private void validateRequest(ChatRequest request) {
        if (request == null || request.question() == null || request.question().isBlank()) {
            log.error("Invalid ChatRequest: request or question is null/empty.");
            splunkLogger.it(SplunkEntry.take(new LogData().setMessage("Invalid ChatRequest: request or question is null/empty.")));
            throw new IllegalArgumentException("ChatRequest and question must not be null or empty.");
        } else if (request.domainId() != null) {
            // todo verify if user has access to the domain-id
            return;
        }
    }

    private static ChatResultCode mapLLMRejectionCodeToError(String llmErrorCode) {
        if (llmErrorCode.contains("REJECT_AT_LLM_NO_DATA_MUTATION")) {
            return REJECT_AT_LLM_NO_DATA_MUTATION;
        } else if (llmErrorCode.contains("REJECT_AT_LLM_OUT_OF_SCOPE")) {
            return REJECT_AT_LLM_OUT_OF_SCOPE;
        } else if (llmErrorCode.contains("REJECT_AT_LLM_INVALID_DATE_RANGE")) {
            return REJECT_AT_LLM_INVALID_DATE_RANGE;
        } else {
            return ERROR;
        }
    }

}
