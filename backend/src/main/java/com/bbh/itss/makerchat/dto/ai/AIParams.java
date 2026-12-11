package com.bbh.itss.makerchat.dto.ai;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AIParams {
    private String prompt;
    private String system_prompt;
}
