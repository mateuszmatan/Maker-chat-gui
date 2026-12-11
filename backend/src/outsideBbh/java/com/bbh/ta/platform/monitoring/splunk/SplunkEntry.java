package com.bbh.ta.platform.monitoring.splunk;

/** Stand-in for the BBH Splunk library, used only by builds outside the BBH network (-PoutsideBbh). */
public record SplunkEntry(Object data) {

    public static SplunkEntry take(Object data) {
        return new SplunkEntry(data);
    }
}
