package com.bbh.itss.makerchat.service.admin;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import com.bbh.itss.makerchat.dto.admin.AdminDtos.DomainInfo;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.DomainRequest;
import com.bbh.itss.makerchat.entity.service.BackendService;
import com.bbh.itss.makerchat.entity.user.domain.DomainRegistry;
import com.bbh.itss.makerchat.repository.BackendServiceRepository;
import com.bbh.itss.makerchat.repository.ConfigRepository;
import com.bbh.itss.makerchat.repository.ConfigRepository.DomainVersions;
import com.bbh.itss.makerchat.repository.DomainRegistryRepository;
import com.bbh.itss.makerchat.repository.EventRepository;
import com.bbh.itss.makerchat.repository.EventRepository.DomainActivity;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@Service
@RequiredArgsConstructor
public class DomainAdminService {
    private static final String NAME_TAKEN = "A domain named %s already exists.";
    private static final String HAS_PROMPTS = "Domain %s has prompts and cannot be deleted. Disable it instead.";

    private final DomainRegistryRepository domainRepository;
    private final ConfigRepository configRepository;
    private final EventRepository eventRepository;
    private final BackendServiceRepository serviceRepository;
    private final AccessService accessService;

    @Transactional(readOnly = true)
    public List<DomainInfo> list() {
        Map<Long, DomainActivity> activity = eventRepository.findDomainActivity().stream()
                .collect(Collectors.toMap(DomainActivity::getDomainId, Function.identity(), (first, second) -> first));
        Map<Long, Long> versions = configRepository.countVersionsPerDomain().stream()
                .collect(Collectors.toMap(DomainVersions::getDomainId, DomainVersions::getVersions, Long::sum));
        Map<Long, String> services = serviceRepository.findAllByOrderByDomainIdAscServiceIdAsc().stream()
                .collect(Collectors.groupingBy(BackendService::getDomainId,
                        Collectors.mapping(BackendService::getName, Collectors.joining(", "))));
        return domainRepository.findAllByOrderByDomainIdAsc().stream()
                .map(domain -> info(domain, services.get(domain.getDomainId()), versions.getOrDefault(domain.getDomainId(), 0L),
                        activity.get(domain.getDomainId())))
                .toList();
    }

    @Transactional
    public DomainInfo add(DomainRequest request) {
        String name = request.name().trim();
        if (domainRepository.existsByDomainDisplayNameIgnoreCase(name)) {
            throw new ResponseStatusException(CONFLICT, NAME_TAKEN.formatted(name));
        }
        LocalDateTime now = LocalDateTime.now();
        DomainRegistry saved = domainRepository.save(new DomainRegistry()
                .setDomainDisplayName(name)
                .setDisabledTimestamp(Boolean.FALSE.equals(request.enabled()) ? now : null)
                .setCreatedBy(accessService.currentLanId())
                .setCreatedTimestamp(now));
        log.info("[DOMAINS] domain {} added as {}: {}", saved.getDomainId(), state(saved), name);
        return info(saved, null, 0L, null);
    }

    @Transactional
    public DomainInfo edit(Long id, DomainRequest request) {
        DomainRegistry domain = domain(id);
        String name = request.name().trim();
        if (domainRepository.existsByDomainDisplayNameIgnoreCaseAndDomainIdNot(name, id)) {
            throw new ResponseStatusException(CONFLICT, NAME_TAKEN.formatted(name));
        }
        LocalDateTime now = LocalDateTime.now();
        boolean enabled = Optional.ofNullable(request.enabled()).orElseGet(domain::isEnabled);
        if (enabled != domain.isEnabled()) {
            domain.setDisabledTimestamp(enabled ? null : now);
        }
        domainRepository.save(domain.setDomainDisplayName(name)
                .setUpdatedBy(accessService.currentLanId())
                .setUpdatedTimestamp(now));
        log.info("[DOMAINS] domain {} changed, now {}: {}", id, state(domain), name);
        return list().stream().filter(listed -> listed.id().equals(id)).findFirst().orElseGet(() -> info(domain, null, 0L, null));
    }

    @Transactional
    public void delete(Long id) {
        DomainRegistry domain = domain(id);
        if (configRepository.existsByDomainId(id) || eventRepository.existsByChatGroupDomainId(id)) {
            throw new ResponseStatusException(CONFLICT, HAS_PROMPTS.formatted(domain.getDomainDisplayName()));
        }
        List<BackendService> services = serviceRepository.findByDomainIdOrderByServiceIdAsc(id);
        serviceRepository.deleteAll(services);
        domainRepository.delete(domain);
        log.info("[DOMAINS] domain {} deleted: {}, services removed with it: {}", id, domain.getDomainDisplayName(),
                services.stream().map(BackendService::getName).toList());
    }

    private DomainRegistry domain(Long id) {
        return Optional.ofNullable(domainRepository.findByDomainId(id))
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Domain " + id + " not found"));
    }

    private static String state(DomainRegistry domain) {
        return domain.isEnabled() ? "enabled" : "disabled";
    }

    private static DomainInfo info(DomainRegistry domain, String services, long versions, DomainActivity activity) {
        long prompts = activity == null ? 0L : activity.getPrompts();
        return new DomainInfo(domain.getDomainId(), domain.getDomainDisplayName(), domain.getActiveConfigVersion(), services,
                domain.isEnabled(), versions, prompts, activity == null ? null : activity.getLastPrompt(),
                versions == 0 && prompts == 0, domain.getCreatedBy(), domain.getCreatedTimestamp(),
                domain.getUpdatedBy(), domain.getUpdatedTimestamp());
    }
}
