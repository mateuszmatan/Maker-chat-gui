package com.bbh.itss.makerchat.service.admin;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import com.bbh.itss.makerchat.dto.admin.AdminDtos.BackendServiceInfo;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.BackendServiceRequest;
import com.bbh.itss.makerchat.entity.service.BackendService;
import com.bbh.itss.makerchat.entity.service.BackendServiceType;
import com.bbh.itss.makerchat.entity.service.ServiceAddress;
import com.bbh.itss.makerchat.entity.user.domain.DomainRegistry;
import com.bbh.itss.makerchat.repository.BackendServiceRepository;
import com.bbh.itss.makerchat.repository.DomainRegistryRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@Service
@RequiredArgsConstructor
public class BackendServiceRegistry {
    private static final String NAME_TAKEN = "A service named %s is already registered.";
    private static final String PORT_DIFFERS = "The REST endpoint address names port %d, but the port is %d. "
            + "Remove the port from the address or enter the same port.";

    private final BackendServiceRepository repository;
    private final DomainRegistryRepository domainRepository;
    private final AccessService accessService;

    @Transactional(readOnly = true)
    public List<BackendServiceInfo> list() {
        Map<Long, String> domainNames = domainNames();
        return repository.findAllByOrderByDomainIdAscServiceIdAsc().stream().map(service -> info(service, domainNames)).toList();
    }

    public List<BackendService> all() {
        return repository.findAllByOrderByDomainIdAscServiceIdAsc();
    }

    public List<BackendService> ofType(BackendServiceType type) {
        return repository.findByTypeOrderByServiceIdAsc(type);
    }

    public List<BackendService> forDomain(Long domainId, BackendServiceType type) {
        return domainId == null ? List.of() : repository.findByDomainIdAndTypeOrderByServiceIdAsc(domainId, type);
    }

    public String labelFor(Long domainId) {
        return domainId == null ? null : label(repository.findByDomainIdOrderByServiceIdAsc(domainId));
    }

    public String labelFor(Long domainId, BackendServiceType type) {
        return label(forDomain(domainId, type));
    }

    private static String label(List<BackendService> services) {
        return services.isEmpty() ? null : services.stream().map(BackendService::getName).collect(Collectors.joining(", "));
    }

    @Transactional
    public BackendServiceInfo add(BackendServiceRequest request) {
        String name = checked(request, null);
        BackendService service = new BackendService()
                .setCreatedBy(accessService.currentLanId())
                .setCreatedTimestamp(LocalDateTime.now());
        BackendService saved = repository.save(apply(service, name, request));
        log.info("[SERVICE-REGISTRY] {} added: {} service of domain {} at {}", saved.getName(), saved.getType(),
                saved.getDomainId(), saved.endpoint());
        return info(saved, domainNames());
    }

    @Transactional
    public BackendServiceInfo edit(Long id, BackendServiceRequest request) {
        BackendService service = service(id);
        String name = checked(request, id);
        BackendService saved = repository.save(apply(service, name, request)
                .setUpdatedBy(accessService.currentLanId())
                .setUpdatedTimestamp(LocalDateTime.now()));
        log.info("[SERVICE-REGISTRY] {} changed: {} service of domain {} at {}", saved.getName(), saved.getType(),
                saved.getDomainId(), saved.endpoint());
        return info(saved, domainNames());
    }

    @Transactional
    public void delete(Long id) {
        BackendService service = service(id);
        repository.delete(service);
        log.info("[SERVICE-REGISTRY] {} removed", service.getName());
    }

    private BackendService service(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Service " + id + " not found"));
    }

    private String checked(BackendServiceRequest request, Long id) {
        String name = request.name().trim();
        boolean taken = id == null ? repository.existsByNameIgnoreCase(name) : repository.existsByNameIgnoreCaseAndServiceIdNot(name, id);
        if (taken) {
            throw new ResponseStatusException(CONFLICT, NAME_TAKEN.formatted(name));
        }
        if (!domainRepository.existsById(request.domainId())) {
            throw new ResponseStatusException(BAD_REQUEST, "Domain " + request.domainId() + " is not registered.");
        }
        ServiceAddress.problem(request.endpointUrl()).ifPresent(problem -> {
            throw new ResponseStatusException(BAD_REQUEST, "The REST endpoint address " + problem + ".");
        });
        ServiceAddress.portOf(request.endpointUrl()).filter(port -> !port.equals(request.port())).ifPresent(port -> {
            throw new ResponseStatusException(BAD_REQUEST, PORT_DIFFERS.formatted(port, request.port()));
        });
        if (!ServiceAddress.isPath(request.healthUrl().trim())) {
            ServiceAddress.problem(request.healthUrl()).ifPresent(problem -> {
                throw new ResponseStatusException(BAD_REQUEST, "The health endpoint address " + problem
                        + ", or it must be a path such as /actuator/health.");
            });
        }
        return name;
    }

    private static BackendService apply(BackendService service, String name, BackendServiceRequest request) {
        return service.setName(name)
                .setType(request.type())
                .setDomainId(request.domainId())
                .setEndpointUrl(request.endpointUrl().trim())
                .setHealthUrl(request.healthUrl().trim())
                .setPort(request.port());
    }

    private Map<Long, String> domainNames() {
        return domainRepository.findAll().stream()
                .collect(Collectors.toMap(DomainRegistry::getDomainId, domain -> String.valueOf(domain.getDomainDisplayName()),
                        (first, second) -> first));
    }

    private static BackendServiceInfo info(BackendService service, Map<Long, String> domainNames) {
        return new BackendServiceInfo(service.getServiceId(), service.getName(), service.getType(), service.getDomainId(),
                domainNames.get(service.getDomainId()), service.getEndpointUrl(), service.getHealthUrl(), service.getPort(),
                service.endpoint(), service.health(), service.getCreatedBy(), service.getCreatedTimestamp(),
                service.getUpdatedBy(), service.getUpdatedTimestamp());
    }
}
