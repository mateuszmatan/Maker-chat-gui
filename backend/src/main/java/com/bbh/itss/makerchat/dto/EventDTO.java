package com.bbh.itss.makerchat.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record EventDTO(Long eventId,
                       String sessionId,
                       String requestId,
                       Long userId,
                       String requestMessage,
                       String responseMessage,
                       DataTableResponseDto responseDataTable,
                       String  executedSql,
                       String  executedKdbSql,
                       LocalDateTime requestTimestamp,
                       LocalDateTime responseTimestamp) {
}
