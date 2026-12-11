package com.bbh.ta.platform.monitoring.splunk;

public record SplunkEntry(Object data) {
    public static SplunkEntry take(Object data) {
        return new SplunkEntry(data);
    }
}
