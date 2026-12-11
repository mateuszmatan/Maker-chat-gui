package com.bbh.ta.platform.monitoring.splunk;

/** Stand-in for the BBH Splunk library, used only by builds outside the BBH network (-PoutsideBbh): logs nothing. */
public class SplunkLogger {

    public void it(Object entry) {
        // no Splunk outside the BBH network
    }

    public static void take(Object entry) {
        // no Splunk outside the BBH network
    }
}
