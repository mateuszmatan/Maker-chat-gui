package com.bbh.ta.platform.ois.configuration;

public record OISPassword(String password) {
    public String getPassword() {
        return password;
    }
}
