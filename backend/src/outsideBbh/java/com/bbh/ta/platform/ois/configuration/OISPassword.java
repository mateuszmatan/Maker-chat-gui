package com.bbh.ta.platform.ois.configuration;

/** Stand-in for the BBH OIS library, used only by builds outside the BBH network (-PoutsideBbh). */
public record OISPassword(String password) {

    public String getPassword() {
        return password;
    }
}
