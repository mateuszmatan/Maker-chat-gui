package com.bbh.itss.makerchat.monitoring.splunk;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class LogData {

    private String message;
    private Object data;
    private Exception error = null;

}
