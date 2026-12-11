package com.bbh.itss.makerchat.service.admin;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import com.bbh.itss.makerchat.config.BackendProperties;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.DomainInfo;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.PromptRequest;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.PromptVersion;
import com.bbh.itss.makerchat.entity.config.Config;
import com.bbh.itss.makerchat.entity.user.domain.DomainRegistry;
import com.bbh.itss.makerchat.repository.ConfigRepository;
import com.bbh.itss.makerchat.repository.DomainRegistryRepository;
import com.bbh.itss.makerchat.repository.EventRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class PromptAdminService {
    private static final String USED_VERSION_KEEPS_ITS_TEXT =
            "Prompt version %d has been used by requests and cannot be changed. Save the text as a new version instead.";
    private static final String USED_VERSION_IS_KEPT = "Prompt version %d has been used by requests and cannot be deleted.";

    private final ConfigRepository configRepository;
    private final DomainRegistryRepository domainRepository;
    private final EventRepository eventRepository;
    private final BackendProperties backends;
    private final AccessService accessService;

    public List<DomainInfo> domains() {
        return domainRepository.findAll().stream().map(d -> new DomainInfo(d.getDomainId(), d.getDomainDisplayName(),
                d.getActiveConfigVersion(), backends.labelFor(d.getDomainId()))).toList();
    }

    public List<PromptVersion> versions(Long domainId) {
        Long active = domain(domainId).getActiveConfigVersion();
        Set<Long> used = eventRepository.findUsedConfigVersions(domainId);
        return configRepository.findByDomainIdOrderByConfigVersionDesc(domainId).stream()
                .map(c -> toDto(c, active, used.contains(c.getConfigVersion()))).toList();
    }

    public Optional<String> promptText(Long domainId, Long version) {
        return Optional.ofNullable(version).flatMap(v -> configRepository.findByDomainIdAndConfigVersion(domainId, v))
                .map(Config::getSystemPromptTemplate).filter(StringUtils::hasText);
    }

    @Transactional
    public PromptVersion add(Long domainId, PromptRequest request) {
        DomainRegistry domain = domain(domainId);
        Optional<Config> latest = configRepository.findByDomainIdOrderByConfigVersionDesc(domainId).stream().findFirst();
        Config config = new Config();
        config.setDomainId(domainId);
        config.setConfigVersion(nextVersion(domainId, latest));
        config.setSystemPromptTemplate(request.prompt());
        config.setCreatedBy(accessService.currentLanId());
        latest.ifPresent(l -> {
            config.setRdfFile(l.getRdfFile());
            config.setMappingFile(l.getMappingFile());
            config.setJsonTermFile(l.getJsonTermFile());
        });
        Config saved = configRepository.save(config);
        return toDto(saved, request.activate() ? activate(domain, saved) : domain.getActiveConfigVersion(), false);
    }

    @Transactional
    public PromptVersion edit(Long id, PromptRequest request) {
        Config config = unusedConfig(id, USED_VERSION_KEEPS_ITS_TEXT);
        config.setSystemPromptTemplate(request.prompt());
        config.setUpdatedBy(accessService.currentLanId());
        configRepository.saveAndFlush(config);
        DomainRegistry domain = domain(config.getDomainId());
        return toDto(config, request.activate() ? activate(domain, config) : domain.getActiveConfigVersion(), false);
    }

    @Transactional
    public PromptVersion activate(Long id) {
        Config config = config(id);
        return toDto(config, activate(domain(config.getDomainId()), config), isUsed(config));
    }

    @Transactional
    public void delete(Long id) {
        Config config = unusedConfig(id, USED_VERSION_IS_KEPT);
        if (Objects.equals(domain(config.getDomainId()).getActiveConfigVersion(), config.getConfigVersion())) {
            throw new ResponseStatusException(CONFLICT, "The active prompt cannot be deleted. Activate another version first.");
        }
        configRepository.delete(config);
    }

    private Long activate(DomainRegistry domain, Config config) {
        domain.setActiveConfigVersion(config.getConfigVersion());
        domain.setUpdatedBy(accessService.currentLanId());
        domain.setUpdatedTimestamp(LocalDateTime.now());
        domainRepository.save(domain);
        return config.getConfigVersion();
    }

    private Long nextVersion(Long domainId, Optional<Config> latest) {
        Stream<Long> stored = latest.map(Config::getConfigVersion).stream();
        Stream<Long> used = eventRepository.findUsedConfigVersions(domainId).stream();
        return Stream.concat(stored, used).max(Long::compare).orElse(0L) + 1;
    }

    private Config config(Long id) {
        return configRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Prompt version " + id + " not found"));
    }

    private Config unusedConfig(Long id, String refusal) {
        Config config = config(id);
        if (isUsed(config)) {
            throw new ResponseStatusException(CONFLICT, refusal.formatted(config.getConfigVersion()));
        }
        return config;
    }

    private boolean isUsed(Config config) {
        return eventRepository.existsByChatGroupDomainIdAndActiveConfigVersion(config.getDomainId(), config.getConfigVersion());
    }

    private DomainRegistry domain(Long domainId) {
        return Optional.ofNullable(domainRepository.findByDomainId(domainId))
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Domain " + domainId + " not found"));
    }

    private static PromptVersion toDto(Config c, Long activeVersion, boolean used) {
        return new PromptVersion(c.getListId(), c.getDomainId(), c.getConfigVersion(), c.getSystemPromptTemplate(),
                Objects.equals(c.getConfigVersion(), activeVersion), used, c.getCreatedBy(), c.getCreatedTimestamp(),
                c.getUpdatedBy(), c.getUpdatedTimestamp());
    }
}
