package com.bbh.itss.makerchat.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;
import com.bbh.itss.makerchat.dto.UserDomainContext;

@Service
public class UserDomainContextService {
    private final Map<String, UserDomainContext> userDomainContextsMap = new ConcurrentHashMap<>();

    public void setContext(String lanId, Long mapId, String domainIds) {
        userDomainContextsMap.put(lanId, new UserDomainContext(mapId, domainIds));
    }

    public UserDomainContext getContextByLanId(String lanId) {
        return userDomainContextsMap.get(lanId);
    }

    public void removeByLanId(String lanId) {
        userDomainContextsMap.remove(lanId);
    }
}
