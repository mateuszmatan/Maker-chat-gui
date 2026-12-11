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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * Prompt versioning per domain. A prompt is the SYSTEM_PROMPT_TEMPLATE of a DIM_CONFIGURATION_LIST row;
 * the active one is the row DIM_DOMAIN_REGISTRY.ACTIVE_CONFIG_VERSION points at, so there is exactly one per domain.
 */
@Service
@RequiredArgsConstructor
public class PromptAdminService {

    private final ConfigRepository configRepository;
    private final DomainRegistryRepository domainRepository;
    private final BackendProperties backends;
    private final AccessService accessService;

    public List<DomainInfo> domains() {
        return domainRepository.findAll().stream().map(d -> new DomainInfo(d.getDomainId(), d.getDomainDisplayName(),
                d.getActiveConfigVersion(), backends.labelFor(d.getDomainId()))).toList();
    }

    public List<PromptVersion> versions(Long domainId) {
        Long active = domain(domainId).getActiveConfigVersion();
        return configRepository.findByDomainIdOrderByConfigVersionDesc(domainId).stream()
                .map(c -> toDto(c, active)).toList();
    }

    /** The prompt the backend services must use for the domain; empty when the domain has none yet. */
    public Optional<String> activePrompt(Long domainId) {
        return Optional.ofNullable(domainId).map(domainRepository::findByDomainId)
                .flatMap(d -> configRepository.findByDomainIdAndConfigVersion(domainId, d.getActiveConfigVersion()))
                .map(Config::getSystemPromptTemplate).filter(StringUtils::hasText);
    }

    /** Every new prompt is a new version; the ontology files of the latest version are carried over. */
    @Transactional
    public PromptVersion add(Long domainId, PromptRequest request) {
        DomainRegistry domain = domain(domainId);
        Optional<Config> latest = configRepository.findByDomainIdOrderByConfigVersionDesc(domainId).stream().findFirst();
        Config config = new Config();
        config.setDomainId(domainId);
        config.setConfigVersion(latest.map(Config::getConfigVersion).orElse(0L) + 1);
        config.setSystemPromptTemplate(request.prompt());
        config.setCreatedBy(accessService.currentLanId());
        latest.ifPresent(l -> {
            config.setRdfFile(l.getRdfFile());
            config.setMappingFile(l.getMappingFile());
            config.setJsonTermFile(l.getJsonTermFile());
        });
        Config saved = configRepository.save(config);
        return toDto(saved, request.activate() ? activate(domain, saved) : domain.getActiveConfigVersion());
    }

    @Transactional
    public PromptVersion edit(Long id, PromptRequest request) {
        Config config = config(id);
        config.setSystemPromptTemplate(request.prompt());
        config.setUpdatedBy(accessService.currentLanId());
        DomainRegistry domain = domain(config.getDomainId());
        return toDto(config, request.activate() ? activate(domain, config) : domain.getActiveConfigVersion());
    }

    @Transactional
    public PromptVersion activate(Long id) {
        Config config = config(id);
        return toDto(config, activate(domain(config.getDomainId()), config));
    }

    @Transactional
    public void delete(Long id) {
        Config config = config(id);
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

    private Config config(Long id) {
        return configRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Prompt version " + id + " not found"));
    }

    private DomainRegistry domain(Long domainId) {
        return Optional.ofNullable(domainRepository.findByDomainId(domainId))
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Domain " + domainId + " not found"));
    }

    private static PromptVersion toDto(Config c, Long activeVersion) {
        return new PromptVersion(c.getListId(), c.getDomainId(), c.getConfigVersion(), c.getSystemPromptTemplate(),
                Objects.equals(c.getConfigVersion(), activeVersion), c.getCreatedBy(), c.getCreatedTimestamp(),
                c.getUpdatedBy(), c.getUpdatedTimestamp());
    }
}
