package com.bbh.itss.makerchat.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.bbh.itss.makerchat.dto.ChatRequest;
import com.bbh.itss.makerchat.entity.Event;
import com.bbh.itss.makerchat.entity.chat.ChatGroup;
import com.bbh.itss.makerchat.entity.config.Config;
import com.bbh.itss.makerchat.repository.ChatGroupRepository;
import com.bbh.itss.makerchat.repository.ConfigRepository;
import com.bbh.itss.makerchat.repository.EventRepository;
import com.bbh.itss.makerchat.service.api.kdb.dto.KdbResponse;
import com.bbh.itss.makerchat.service.exception.NoConfigFoundException;
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatAuditService {

    private final SecurityService securityService;
    private final UserService userService;

    private final EventRepository eventRepository;
    private final ConfigRepository configRepository;
    private final ChatGroupRepository chatGroupRepository;
    private final ObjectMapper objectMapper;
    private final SplunkLogger splunkLogger;

    @Transactional
    public Event recordChatAuditInitEntry(ChatRequest request) {
        log.info("Starting chat audit initialization");

        ChatGroup currentChatGroup;

        String sessionId = securityService.getCurrentUserSessionId();
        log.info("Retrieved sessionId from cookie: {}", sessionId);

        var user = userService.findOrCreateUserProfile();

        if (request.groupId() == null) {
            LocalDateTime timestamp = LocalDateTime.now();
            currentChatGroup = new ChatGroup()
                    .setDomainId(request.domainId())
                    .setGroupName(request.question())
                    .setUserId(user.getUserId())
                    .setCreatedTimestamp(timestamp)
                    .setUpdatedTimestamp(timestamp);
        } else {
            currentChatGroup = chatGroupRepository.findByGroupId(request.groupId());
            currentChatGroup.setUpdatedTimestamp(LocalDateTime.now());
        }
        Event savedEvent = saveEventToChat(currentChatGroup, sessionId, request.question(), user.getUserId());
        log.info("Chat audit initialization completed successfully. Event ID: {}", savedEvent.getEventId());

        return savedEvent;
    }

    @SneakyThrows
    public void recordChatAuditResult(Long eventId, Object result){
        if (eventId==null) {
            log.warn("Cannot record chat audit result - eventId is null");
            return;
        }
        log.info("Starting chat audit dataTable for eventId: {}", eventId);

        String responseMessage;
        if (result instanceof List || result instanceof KdbResponse) {
            responseMessage = objectMapper.writeValueAsString(result);
        } else {
            responseMessage = (String) result;
        }

        eventRepository.findById(eventId).ifPresent(
                event -> {
                    event.setResponseMessage(responseMessage);
                    event.setResponseTimestamp(LocalDateTime.now());
                    eventRepository.save(event);
                });
        log.info("Saved chat dataTable for eventId: {}", eventId);
    }

    public void recordChatAuditStages(Event source) {
        eventRepository.findByEventId(source.getEventId()).ifPresent(event -> eventRepository.save(event
                .setActiveConfigVersion(source.getActiveConfigVersion())
                .setUserDomainMapId(source.getUserDomainMapId())
                .setBackendServiceName(source.getBackendServiceName())
                .setRequestToLLMTimestamp(source.getRequestToLLMTimestamp())
                .setSqlExecutionTimestamp(source.getSqlExecutionTimestamp())
                .setSqlResponseTimestamp(source.getSqlResponseTimestamp())));
    }

    public void recordChatAuditFinalSparql(Long eventId, String sparql) {
        log.info("Starting chat audit final sparql for eventId: {}", eventId);
        eventRepository.findByEventId(eventId).ifPresent(
                event -> {
                    event.setFinalSparql(sparql);
                    event.setResponseFromLLMTimestamp(LocalDateTime.now());
                    eventRepository.save(event);
                });
        log.info("Saved chat final sparql for eventId: {}", eventId);
    }

    public void recordChatAuditResponseFromLLM(Long eventId, String data) {
        log.info("Starting chat audit data for eventId: {}", eventId);
        eventRepository.findByEventId(eventId).ifPresent(
                event -> {
                    event.setResponseFromLLM(data);
                    event.setResponseFromLLMTimestamp(LocalDateTime.now());
                    eventRepository.save(event);
                });
        log.info("Saved chat data for eventId: {}", eventId);
    }

    private Event saveEventToChat(ChatGroup currentChatGroup, String sessionId, String question, Long userId) {

        ChatGroup savedGroup = chatGroupRepository.saveAndFlush(currentChatGroup);

        Event event = new Event();
        event.setRequestId(UUID.randomUUID().toString().replace("-", ""));
        event.setSessionId(sessionId);
        event.setRequestTimestamp(LocalDateTime.now());
        event.setRequestMessage(question);
        event.setUserId(userId);
        event.setChatGroup(savedGroup);

        Event savedEvent = eventRepository.saveAndFlush(event);

        savedGroup.addEvent(savedEvent);

        log.info("Saved chat: {},  with eventId: {}", currentChatGroup.getGroupId(), event.getEventId());
        return event;
    }
}