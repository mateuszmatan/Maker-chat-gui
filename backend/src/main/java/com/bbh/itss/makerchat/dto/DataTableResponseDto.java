package com.bbh.itss.makerchat.dto;

import java.util.List;
import java.util.Map;


public record DataTableResponseDto(DataTableDetails dataTableDetails,
                                   long totalCount,
                                   long actualCount) {
}
