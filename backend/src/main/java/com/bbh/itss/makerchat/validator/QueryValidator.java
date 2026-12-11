package com.bbh.itss.makerchat.validator;

import com.bbh.itss.makerchat.monitoring.splunk.LogData;
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger;
import lombok.extern.slf4j.Slf4j;

import java.util.regex.Pattern;

@Slf4j
public class QueryValidator {

    //No insert, update, delete nor drop allowed
    private static final Pattern FORBIDDEN_COMMANDS = Pattern.compile("^\\s*(INSERT|UPDATE|DELETE|DROP|ALTER|MERGE)", Pattern.CASE_INSENSITIVE);

    public static boolean isQueryValid(String query) {
        if (query != null && FORBIDDEN_COMMANDS.matcher(query).find()) {
            log.warn("Received prompt: \"{}\", contains one of forbidden commands: {}", query, FORBIDDEN_COMMANDS);
            SplunkLogger.take(new LogData().setMessage(String.format("Received query: \"%s\", contains one of forbidden commands: %s", query, FORBIDDEN_COMMANDS)));
            return false;
        }
        return true;
    }

}
