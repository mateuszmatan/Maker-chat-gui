package com.bbh.itss.makerchat.mapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.mapstruct.Mapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import com.bbh.itss.makerchat.dto.ChatGroupDTO;
import com.bbh.itss.makerchat.dto.ChatGroupHistoryDTO;
import com.bbh.itss.makerchat.dto.DataTableDetails;
import com.bbh.itss.makerchat.dto.DataTableResponseDto;
import com.bbh.itss.makerchat.dto.EventDTO;
import com.bbh.itss.makerchat.entity.Event;
import com.bbh.itss.makerchat.entity.chat.ChatGroup;

@Mapper(componentModel = "spring")
public abstract class ChatGroupMapper {

    @Autowired
    protected ObjectMapper objectMapper;

    @Value("${war.data-table.messages-max-count}")
    private int dataTableMessagesMaxCount;

    public abstract ChatGroupDTO chatGroupToChatGroupDTO(ChatGroup chatGroup);

    public abstract ChatGroupHistoryDTO chatGroupToChatGroupHistoryDTO(ChatGroup chatGroup);

    protected EventDTO eventToEventDto(Event event) {
        if (event == null) {
            return null;
        }

        String responseMessage = null;
        DataTableResponseDto dataTableResponseDto = null;

        String executedSql = sqlOrNull(event.getResponseFromLLM());
        String executedKdbSql = null;

        try {
            JsonNode node = objectMapper.readTree(event.getResponseMessage());
            if (node.isObject() && node.has("dataTable")) {
                List<Map<String, String>> rows =
                        objectMapper.convertValue(node.get("dataTable"), new TypeReference<>() {});
                List<String> headers =
                        objectMapper.convertValue(node.get("columns"), new TypeReference<>() {});
                if (rows == null) rows = List.of();
                if (headers == null) headers = List.of();
                dataTableResponseDto = buildDataTableResponse(event.getEventId(), headers, rows);

                String auditedSql = textOrNull(node.get("executedSql"));
                if (auditedSql != null) {
                    executedSql = auditedSql;
                }
                executedKdbSql = textOrNull(node.get("executedKdbSql"));
            } else if (node.isArray()) {
                List<Map<String, String>> rows =
                        objectMapper.convertValue(node, new TypeReference<>() {});
                if (rows == null) rows = List.of();
                List<String> headers = rows.isEmpty()
                        ? List.of()
                        : new ArrayList<>(rows.get(0).keySet());
                dataTableResponseDto = buildDataTableResponse(event.getEventId(), headers, rows);
            } else {
                responseMessage = event.getResponseMessage();
            }
        } catch (Exception e) {
            responseMessage = event.getResponseMessage();
        }
        return new EventDTO(
                event.getEventId(),
                event.getSessionId(),
                event.getRequestId(),
                event.getUserId(),
                event.getRequestMessage(),
                responseMessage,
                dataTableResponseDto,
                executedSql,
                executedKdbSql,
                event.getRequestTimestamp(),
                event.getResponseTimestamp());
    }

    private DataTableResponseDto buildDataTableResponse(long eventId, List<String> headers, List<Map<String, String>> rows) {
        long totalCount = rows.size();
        List<Map<String, String>> limitedRows = rows.stream().limit(dataTableMessagesMaxCount).toList();
        long actualCount = limitedRows.size();
        DataTableDetails dataTableDetails = new DataTableDetails(eventId, headers, limitedRows);
        return new DataTableResponseDto(dataTableDetails, totalCount, actualCount);
    }

    private static String sqlOrNull(String llmResponse) {
        if (llmResponse == null) {
            return null;
        }
        String trimmed = llmResponse.trim();
        return trimmed.regionMatches(true, 0, "select", 0, 6) ? trimmed : null;
    }

    private static String textOrNull(JsonNode node) {
        return (node == null || node.isNull() || node.asText().isBlank()) ? null : node.asText();
    }
}
