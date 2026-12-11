package com.bbh.itss.makerchat.dto;

import java.util.List;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class DataTableDetails {
    private long eventId;
    private List<String> headers;
    private List<Map<String, String>> rows;
}
