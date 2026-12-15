package com.bbh.itss.makerchat.controller.admin;

import com.bbh.itss.makerchat.dto.admin.AdminDtos.DomainInfo;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.Metrics;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.PromptRequest;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.PromptVersion;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.ServiceStatus;
import com.bbh.itss.makerchat.service.admin.EventLogService;
import com.bbh.itss.makerchat.service.admin.PromptAdminService;
import com.bbh.itss.makerchat.service.admin.ServiceStatusService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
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
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin panel", description = "Prompt versions, prompt metrics and the status of the services. Admin permission required.")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin")
public class AdminController {
    private final PromptAdminService prompts;
    private final EventLogService events;
    private final ServiceStatusService services;

    @Operation(summary = "Domains (business services) with their active prompt version and data backend")
    @GetMapping("/domains")
    public List<DomainInfo> domains() {
        return prompts.domains();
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
}
