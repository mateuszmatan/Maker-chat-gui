package com.bbh.securityrequest.validatesession;

/** Stand-in for the BBH security-request library, used only by builds outside the BBH network (-PoutsideBbh). */
public interface UserProfile {

    String getName();

    String getWebId();

    String getEmployeeId();

    String[] getProductPermissions();
}
