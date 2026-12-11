package com.bbh.itss.makerchat.dto.ai;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AIRequest {
    private String workflow_id;
    private String space_code;
    private AIParams params;
}
