package com.bbh.itss.makerchat.dto.results;

import lombok.Getter;

@Getter
public enum ChatResultCode {
    UNKNOWN("Sorry, I don’t have any information on that topic right now."),
    ERROR("Sorry, it looks like something went wrong during answer generation."),
    INVALID_QUERY("Couldn't make a sparql call with UPDATE/INSERT/DELETE/DROP. Please use SELECT only"),
    ERROR_FROM_KDB("Error occurred during execution in KDB"),
    ERROR_FROM_AI("Error occurred while generating the SQL query"),
    NO_BACKEND_SERVICE("No backend service is registered for this domain. An administrator can add one in the Admin panel under Services."),
    DOMAIN_DISABLED("This domain is disabled and takes no questions. Start a new chat in another domain."),
    REJECT_AT_LLM_NO_DATA_MUTATION("REJECT: I cannot modify data. Only query data is allowed."),
    REJECT_AT_LLM_OUT_OF_SCOPE("REJECT: I don't have enough information to answer that request under the supported domain."),
    REJECT_AT_LLM_INVALID_DATE_RANGE("REJECT: A valid date range is required for your FX queries. Examples: \"in 2025\", \"since 2023\", \"yesterday\"");
    final String result;

    ChatResultCode(String result) {
        this.result = result;
    }
}
