package com.bbh.securityrequest.validatesession;

public interface UserProfile {
    String getName();

    String getWebId();

    String getEmployeeId();

    String[] getProductPermissions();
}
