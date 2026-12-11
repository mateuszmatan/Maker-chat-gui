package com.bbh.securityrequest.validatesession;

import lombok.Data;

/** Stand-in for the BBH security-request library, used only by builds outside the BBH network (-PoutsideBbh). */
@Data
public class UserProfileImpl implements UserProfile {
    private String name;
    private String webId;
    private String employeeId;
    private String[] productPermissions;
}
