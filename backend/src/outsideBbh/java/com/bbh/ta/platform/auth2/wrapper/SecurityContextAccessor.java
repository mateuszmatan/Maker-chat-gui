package com.bbh.ta.platform.auth2.wrapper;

import com.bbh.securityrequest.validatesession.UserProfile;
import com.bbh.securityrequest.validatesession.UserProfileImpl;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;

/**
 * Stand-in for the BBH Auth2 wrapper, used only by builds outside the BBH network (-PoutsideBbh).
 * There is no login out there: every request runs as the user configured under auth2.properties.userProfile.
 */
public class SecurityContextAccessor {

    @Value("${auth2.properties.userProfile.webId:LOCAL01}")
    private String webId = "LOCAL01";

    @Value("${auth2.properties.userProfile.productPermissions:admin}")
    private String[] productPermissions = {"admin"};

    public Optional<UserProfile> getUserProfile() {
        UserProfileImpl profile = new UserProfileImpl();
        profile.setWebId(webId);
        profile.setEmployeeId(webId);
        profile.setName(webId);
        profile.setProductPermissions(productPermissions);
        return Optional.of(profile);
    }
}
