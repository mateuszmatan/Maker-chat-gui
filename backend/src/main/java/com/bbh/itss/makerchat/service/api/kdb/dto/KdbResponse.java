package com.bbh.itss.makerchat.service.api.kdb.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.*;

import java.util.List;
import java.util.Map;

@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class KdbResponse {
    private List<Map<String, String>> dataTable;
    private List<String> columns;
    private String executedKdbSql;
    private String executedSql;
    private String error;
    private Long durationMs;
    private Long rowCount;
    private String traceId;
}
