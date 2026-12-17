package com.bbh.itss.makerchat.controller.admin;

import com.bbh.itss.makerchat.dto.admin.AdminDtos.BackendServiceInfo;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.BackendServiceRequest;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.DomainInfo;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.DomainRequest;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.Metrics;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.PromptRequest;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.PromptVersion;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.ServiceStatus;
import com.bbh.itss.makerchat.service.admin.BackendServiceRegistry;
import com.bbh.itss.makerchat.service.admin.DomainAdminService;
import com.bbh.itss.makerchat.service.admin.EventLogService;
import com.bbh.itss.makerchat.service.admin.PromptAdminService;
import com.bbh.itss.makerchat.service.admin.ServiceStatusService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin panel", description = "Domains, prompt versions, prompt metrics, the backend services and their status. Admin permission required.")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin")
public class AdminController {
    private final PromptAdminService prompts;
    private final EventLogService events;
    private final ServiceStatusService services;
    private final BackendServiceRegistry registry;
    private final DomainAdminService domains;

    @Operation(summary = "Domains with their state, active prompt version, backend services and the time of the last prompt",
            description = "A domain is deletable while it has neither prompt versions nor prompts from users.")
    @GetMapping("/domains")
    public List<DomainInfo> domains() {
        return domains.list();
    }

    @Operation(summary = "Add a domain", description = "The domain is enabled unless enabled is false. An enabled domain is offered in the chat.")
    @PostMapping("/domains")
    @ResponseStatus(HttpStatus.CREATED)
    public DomainInfo addDomain(@Valid @RequestBody DomainRequest request) {
        return domains.add(request);
    }

    @Operation(summary = "Rename a domain, disable it or enable it",
            description = "A disabled domain is not offered in the chat and takes no questions. Its prompts, services and events are kept."
                    + " Without enabled the state stays as it is.")
    @PutMapping("/domains/{id}")
    public DomainInfo editDomain(@PathVariable Long id, @Valid @RequestBody DomainRequest request) {
        return domains.edit(id, request);
    }

    @Operation(summary = "Delete a domain that has neither prompt versions nor prompts from users",
            description = "The backend services registered for the domain are removed with it. A domain with prompts can only be disabled.")
    @DeleteMapping("/domains/{id}")
    public void deleteDomain(@PathVariable Long id) {
        domains.delete(id);
    }

    @Operation(summary = "All prompt versions of a domain, newest first, each marked as used when a request refers to it")
    @GetMapping("/domains/{domainId}/prompts")
    public List<PromptVersion> versions(@PathVariable Long domainId) {
        return prompts.versions(domainId);
    }

    @Operation(summary = "Add a prompt as a new version of the domain")
    @PostMapping("/domains/{domainId}/prompts")
    public PromptVersion addPrompt(@PathVariable Long domainId, @Valid @RequestBody PromptRequest request) {
        return prompts.add(domainId, request);
    }

    @Operation(summary = "Edit the text of a prompt version that no request has used")
    @PutMapping("/prompts/{id}")
    public PromptVersion editPrompt(@PathVariable Long id, @Valid @RequestBody PromptRequest request) {
        return prompts.edit(id, request);
    }

    @Operation(summary = "Make a prompt version the active one of its domain")
    @PutMapping("/prompts/{id}/active")
    public PromptVersion activatePrompt(@PathVariable Long id) {
        return prompts.activate(id);
    }

    @Operation(summary = "Delete a prompt version that is neither active nor used by a request")
    @DeleteMapping("/prompts/{id}")
    public void deletePrompt(@PathVariable Long id) {
        prompts.delete(id);
    }

    @Operation(summary = "Prompts per day / user / domain with failure percentage and p95 duration (default: last 30 days)")
    @GetMapping("/metrics")
    public Metrics metrics(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to) {
        return events.metrics(from, to);
    }

    @Operation(summary = "Status of the services the application calls and of the audit database",
            description = "Every service is asked when the list is requested; an answer is reused for five seconds."
                    + " A service is up when it answers with an HTTP status below 500 within the time limit."
                    + " lastResponse is the last time the service answered a check since the application started.")
    @GetMapping("/services")
    public List<ServiceStatus> services() {
        return services.current();
    }

    @Operation(summary = "Backend services the chat sends queries to, ordered by domain and by the order in which they were added")
    @GetMapping("/backend-services")
    public List<BackendServiceInfo> backendServices() {
        return registry.list();
    }

    @Operation(summary = "Add a backend service to a domain",
            description = "The service takes queries at once. Several services can serve one domain; they are asked in the order"
                    + " in which they were added, and the next one is asked when a service does not respond.")
    @PostMapping("/backend-services")
    @ResponseStatus(HttpStatus.CREATED)
    public BackendServiceInfo addBackendService(@Valid @RequestBody BackendServiceRequest request) {
        return registry.add(request);
    }

    @Operation(summary = "Change a backend service")
    @PutMapping("/backend-services/{id}")
    public BackendServiceInfo editBackendService(@PathVariable Long id, @Valid @RequestBody BackendServiceRequest request) {
        return registry.edit(id, request);
    }

    @Operation(summary = "Remove a backend service", description = "Events keep the name of the service that answered them.")
    @DeleteMapping("/backend-services/{id}")
    public void deleteBackendService(@PathVariable Long id) {
        registry.delete(id);
    }
}
