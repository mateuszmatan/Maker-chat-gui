package com.bbh.securityrequest.validatesession;

import lombok.Data;

@Data
public class UserProfileImpl implements UserProfile {
    private String name;
    private String webId;
    private String employeeId;
    private String[] productPermissions;
}
