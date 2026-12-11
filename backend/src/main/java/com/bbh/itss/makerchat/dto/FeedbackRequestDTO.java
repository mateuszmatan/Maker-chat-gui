package com.bbh.itss.makerchat.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class FeedbackRequestDTO {
    private Long eventId;

    @JsonProperty("isPositive")
    private boolean isPositive;

    private Long issueReasonId;

    private String comment;
}