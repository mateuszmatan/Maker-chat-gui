package com.bbh.itss.makerchat.dto;

public record ChatResponse(DataTableResponseDto dataTable,
                           String message,
                           Long groupId,
                           Long eventId,
                           String sql,
                           String kdbSql) {
}