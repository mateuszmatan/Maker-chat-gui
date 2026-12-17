package com.bbh.itss.makerchat.service;

import static com.bbh.itss.makerchat.dto.results.ChatResultCode.DOMAIN_DISABLED;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.ERROR;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.INVALID_QUERY;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.NO_BACKEND_SERVICE;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.REJECT_AT_LLM_INVALID_DATE_RANGE;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.REJECT_AT_LLM_NO_DATA_MUTATION;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.REJECT_AT_LLM_OUT_OF_SCOPE;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.UNKNOWN;
import static com.bbh.itss.makerchat.utils.ErrorMessages.abbreviate;
import static com.bbh.itss.makerchat.utils.ErrorMessages.connectionFailure;
import static com.bbh.itss.makerchat.utils.ErrorMessages.notResponding;
import static com.bbh.itss.makerchat.utils.ErrorMessages.rootMessage;
import static java.time.LocalDateTime.now;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import com.bbh.itss.makerchat.dto.ChatRequest;
import com.bbh.itss.makerchat.dto.ChatResponse;
import com.bbh.itss.makerchat.dto.DataTableDetails;
import com.bbh.itss.makerchat.dto.DataTableResponseDto;
import com.bbh.itss.makerchat.dto.results.ChatResultCode;
import com.bbh.itss.makerchat.entity.Event;
import com.bbh.itss.makerchat.entity.service.BackendService;
import com.bbh.itss.makerchat.entity.service.BackendServiceType;
import com.bbh.itss.makerchat.monitoring.splunk.LogData;
import com.bbh.itss.makerchat.repository.DomainRegistryRepository;
import com.bbh.itss.makerchat.service.admin.BackendServiceRegistry;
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
    private final BackendServiceRegistry registry;

    private final SplunkLogger splunkLogger;

    @Value("${war.data-table.messages-max-count}")
    private int dataTableMessagesMaxCount;

    public ChatResponse processChatRequest(ChatRequest request) {
        validateRequest(request);
        Event event = chatAuditService.recordChatAuditInitEntry(request);
        String question = request.question();
        Long domainId = request.domainId();

        try {
            if (isDisabled(domainId)) {
                log.warn("Domain {} is disabled, Event ID: {}", domainId, event.getEventId());
                return refused(event, DOMAIN_DISABLED);
            }
            List<BackendService> sqlServices = registry.forDomain(domainId, BackendServiceType.SQL);
            if (!sqlServices.isEmpty()) {
                try {
                    return handleDataServiceRequest(question, event, domainId, sqlServices);
                } finally {
                    auditStages(event);
                }
            }
            List<BackendService> idfServices = registry.forDomain(domainId, BackendServiceType.IDF);
            if (!idfServices.isEmpty()) {
                try {
                    return handlePreparedQueryRequest(question, event, idfServices);
                } finally {
                    auditStages(event);
                }
            }
            log.warn("No backend service is registered for domain {}, Event ID: {}", domainId, event.getEventId());
            return refused(event, NO_BACKEND_SERVICE);
        } catch (ServiceUnavailableException e) {
            log.error("Service unavailable error:", e);
            splunkLogger.it(SplunkEntry.take(new LogData().setMessage(String.format("Service unavailable error: %s", e))));
            chatAuditService.recordChatAuditResult(event.getEventId(), e.getMessage());
            return new ChatResponse(null, e.getMessage(),
                    event.getChatGroup().getGroupId(), event.getEventId(), null, null);
        } catch (Exception e) {
            log.error("Error processing chat request.", e);
            splunkLogger.it(SplunkEntry.take(new LogData().setMessage(String.format("Error processing chat request: %s", e))));
            String userMessage = ERROR.getResult() + " (reference: Event ID " + event.getEventId() + ")";
            chatAuditService.recordChatAuditResult(event.getEventId(), userMessage);
            return new ChatResponse(null, userMessage,
                    event.getChatGroup().getGroupId(), event.getEventId(), null, null);
        }
    }

    private boolean isDisabled(Long domainId) {
        return Optional.ofNullable(domainId).map(domainRegistryRepository::findByDomainId)
                .filter(domain -> !domain.isEnabled()).isPresent();
    }

    private ChatResponse refused(Event event, ChatResultCode code) {
        chatAuditService.recordChatAuditResult(event.getEventId(), code.getResult());
        return new ChatResponse(null, code.getResult(), event.getChatGroup().getGroupId(), event.getEventId(), null, null);
    }

    private ChatResponse handlePreparedQueryRequest(String question, Event event, List<BackendService> services) {
        String sparql = promptMock.getPromptsPerCurrentEnv().get(question);
        if (sparql == null) {
            chatAuditService.recordChatAuditResult(event.getEventId(), UNKNOWN.getResult());
            return new ChatResponse(null, UNKNOWN.getResult(), event.getChatGroup().getGroupId(), event.getEventId(), null, null);
        }
        chatAuditService.recordChatAuditResponseFromLLM(event.getEventId(), sparql);
        if (!QueryValidator.isQueryValid(sparql)) {
            chatAuditService.recordChatAuditResult(event.getEventId(), INVALID_QUERY.getResult());
            return new ChatResponse(null, INVALID_QUERY.getResult(), event.getChatGroup().getGroupId(), event.getEventId(), null, null);
        }
        chatAuditService.recordChatAuditFinalSparql(event.getEventId(), sparql);
        List<Map<String, String>> resultDataTable = askInTurn(services, event, service -> idfSparqlService.querySparql(service, sparql));
        chatAuditService.recordChatAuditResult(event.getEventId(), resultDataTable);
        log.info("Returning chat response for Event ID: {}", event.getEventId());
        splunkLogger.it(SplunkEntry.take(new LogData().setMessage(
                String.format("Returning chat response for Event ID: %s", event.getEventId()))));
        return new ChatResponse(getDataTableResponse(event.getEventId(), List.of(), resultDataTable),
                null, event.getChatGroup().getGroupId(), event.getEventId(), null, null);
    }

    private <T> T askInTurn(List<BackendService> services, Event event, Function<BackendService, T> query) {
        List<String> failures = new ArrayList<>();
        for (BackendService service : services) {
            event.setBackendServiceName(service.getName());
            try {
                return query.apply(service);
            } catch (ServiceUnavailableException e) {
                failures.add(notResponding(service.getName(), e.getMessage()));
            } catch (WebClientRequestException e) {
                failures.add(notResponding(service.getName(), connectionFailure(e)));
            }
            log.warn("Event ID: {}: {}", event.getEventId(), failures.get(failures.size() - 1));
        }
        throw new ServiceUnavailableException(String.join(" ", failures));
    }

    @NotNull
    private ChatResponse handleDataServiceRequest(String question, Event event, Long domainId, List<BackendService> services) {
        log.info("Started processing chat request for domain {} prompt: {}", domainId, question);

        event.setActiveConfigVersion(domainRegistryRepository.findByDomainId(domainId).getActiveConfigVersion());
        String currentLanId = userService.findOrCreateUserProfile().getUserLanId();
        event.setUserDomainMapId(userDomainContextService.getContextByLanId(currentLanId).mapId());
        auditStages(event);
        event.setRequestToLLMTimestamp(now());

        Long eventId = event.getEventId();
        Long groupId = event.getChatGroup().getGroupId();

        String response;
        try {
            response = aiService.translatePromptToQuery(question, domainId, event.getActiveConfigVersion());
        } catch (AiLabException e) {
            log.error("SQL generation failed for Event ID: {} [{}]: {}", eventId, e.getReason(), e.getMessage());
            splunkLogger.it(SplunkEntry.take(new LogData().setMessage(
                    String.format("SQL generation failed for Event ID: %s [%s]: %s", eventId, e.getReason(), e.getMessage()))));
            String userMessage = e.isServiceNotResponding() ? e.getUserMessage()
                    : ChatResultCode.ERROR_FROM_AI.getResult() + ": " + e.getUserMessage();
            auditResult(eventId, userMessage);
            return new ChatResponse(null, userMessage, groupId, eventId, null, null);
        }
        log.info("Received response from LLM: {}", response);

        if (response == null || !response.toLowerCase().contains("select")) {
            String raw = response == null ? "" : response;
            ChatResultCode code = mapLLMRejectionCodeToError(raw);
            String errorResponseToDisplay = code.getResult();
            if (code == ERROR) {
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

        auditLlmResponse(eventId, response);
        event.setResponseMessage(response);
        event.setResponseTimestamp(now());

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

        KdbResponse kdbResponse;
        try {
            event.setSqlExecutionTimestamp(now());
            kdbResponse = askInTurn(services, event, service -> kdbSqlService.querySql(service.endpoint(), response, event.getRequestId()));
            event.setSqlResponseTimestamp(now());
            if (kdbResponse != null) {
                event.setSqlExecuted(kdbResponse.getExecutedSql());
            }
        } catch (KdbQueryException e) {
            log.error("kdb error for Event ID: {}, HTTP {}, generated SQL: {}, kdb error: {}",
                    eventId, e.getHttpStatus(), response, e.getKdbError(), e);
            return kdbFailure(eventId, groupId, response, e.getKdbSql(), executionError(e.getKdbError()));
        } catch (ServiceUnavailableException e) {
            log.error("No data service answered Event ID: {}, generated SQL: {}: {}", eventId, response, e.getMessage());
            return kdbFailure(eventId, groupId, response, null, e.getMessage());
        } catch (Exception e) {
            log.error("kdb error for Event ID: {}, generated SQL: {}", eventId, response, e);
            return kdbFailure(eventId, groupId, response, null, executionError(rootMessage(e)));
        }

        if (kdbResponse == null) {
            log.error("{} returned an empty response for Event ID: {}, generated SQL: {}", event.getBackendServiceName(), eventId, response);
            return kdbFailure(eventId, groupId, response, null, executionError(event.getBackendServiceName() + " returned an empty response"));
        }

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
    }

    private ChatResponse kdbFailure(Long eventId, Long groupId, String sql, String kdbSql, String userMessage) {
        splunkLogger.it(SplunkEntry.take(new LogData().setMessage(
                String.format("kdb error for Event ID: %s - %s, generated SQL: %s", eventId, userMessage, sql))));
        auditResult(eventId, userMessage);
        return new ChatResponse(null, userMessage, groupId, eventId, sql, kdbSql);
    }

    private static String executionError(String detail) {
        return ChatResultCode.ERROR_FROM_KDB.getResult() + (detail != null && !detail.isBlank() ? ": " + detail : "");
    }

    private void auditResult(Long eventId, Object result) {
        try {
            chatAuditService.recordChatAuditResult(eventId, result);
        } catch (Exception e) {
            log.error("Failed to audit result for Event ID: {}", eventId, e);
        }
    }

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
