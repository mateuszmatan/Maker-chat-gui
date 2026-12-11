package com.bbh.itss.makerchat.controller.admin;

import com.bbh.itss.makerchat.dto.admin.AdminDtos.DomainInfo;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.Metrics;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.PromptRequest;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.PromptVersion;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.RoleInfo;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.RoleRequest;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.UserInfo;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.UserRequest;
import com.bbh.itss.makerchat.service.admin.EventLogService;
import com.bbh.itss.makerchat.service.admin.PromptAdminService;
import com.bbh.itss.makerchat.service.admin.UserAdminService;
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

@Tag(name = "Admin panel", description = "Prompt versions, users and roles, prompt metrics. Admin permission required.")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin")
public class AdminController {
    private final PromptAdminService prompts;
    private final UserAdminService users;
    private final EventLogService events;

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

    @Operation(summary = "Users with permissions and disabled flag")
    @GetMapping("/users")
    public List<UserInfo> users() {
        return users.users();
    }

    @Operation(summary = "Add a user")
    @PostMapping("/users")
    public UserInfo addUser(@Valid @RequestBody UserRequest request) {
        return users.saveUser(null, request);
    }

    @Operation(summary = "Edit a user's permissions, or disable / enable the user")
    @PutMapping("/users/{id}")
    public UserInfo editUser(@PathVariable Long id, @Valid @RequestBody UserRequest request) {
        return users.saveUser(id, request);
    }

    @Operation(summary = "AdminLite role to configuration mappings")
    @GetMapping("/roles")
    public List<RoleInfo> roles() {
        return users.roles();
    }

    @Operation(summary = "Add a role mapping")
    @PostMapping("/roles")
    public RoleInfo addRole(@Valid @RequestBody RoleRequest request) {
        return users.saveRole(null, request);
    }

    @Operation(summary = "Edit a role mapping")
    @PutMapping("/roles/{id}")
    public RoleInfo editRole(@PathVariable Long id, @Valid @RequestBody RoleRequest request) {
        return users.saveRole(id, request);
    }

    @Operation(summary = "Delete a role mapping")
    @DeleteMapping("/roles/{id}")
    public void deleteRole(@PathVariable Long id) {
        users.deleteRole(id);
    }

    @Operation(summary = "Prompts per day / user / domain with failure percentage and p95 duration (default: last 30 days)")
    @GetMapping("/metrics")
    public Metrics metrics(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to) {
        return events.metrics(from, to);
    }
}
