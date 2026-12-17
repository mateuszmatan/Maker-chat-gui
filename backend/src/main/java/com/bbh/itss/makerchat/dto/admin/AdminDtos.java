package com.bbh.itss.makerchat.dto.admin;

import com.bbh.itss.makerchat.entity.service.BackendServiceType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AdminDtos {
    public record Access(String lanId, boolean admin, boolean gpm) {}

    public record DomainInfo(Long id, String name, Long activeVersion, String backend, boolean enabled, long promptVersions,
                             long prompts, LocalDateTime lastPrompt, boolean deletable,
                             String createdBy, LocalDateTime createdTimestamp,
                             String updatedBy, LocalDateTime updatedTimestamp) {}

    public record DomainRequest(@NotBlank @Size(max = 255) String name, Boolean enabled) {}

    public record PromptVersion(Long id, Long domainId, Long version, String prompt, boolean active, boolean used,
                                String createdBy, LocalDateTime createdTimestamp,
                                String updatedBy, LocalDateTime updatedTimestamp) {}

    public record PromptRequest(@NotBlank String prompt, boolean activate) {}

    public record EventRow(Long eventId, String lanId, LocalDateTime requestTimestamp, String promptStart,
                           Long domainId, boolean failed, Long durationMs, String failure) {}

    public record PageResult<T>(List<T> content, long totalElements) {}

    public enum StepStatus { SUCCESS, FAILED, REJECTED, SKIPPED, UNKNOWN }

    public record Stage(String key, String name, StepStatus status, LocalDateTime startedAt, Long durationMs,
                        String error, Map<String, Object> details) {}

    public record Participant(String key, String name, String role) {}

    @Builder
    public record Hop(int step, String stage, String from, String to, String label, StepStatus status, LocalDateTime at,
                      Long durationMs, Integer timedFromStep, boolean reported, String note, String error,
                      Map<String, Object> details) {}

    public record EventDetails(EventRow event, List<Stage> stages, List<Participant> participants, List<Hop> path) {}

    public record Bucket(String key, long prompts, long failures, double failurePct, long p95Ms) {}

    public record Metrics(Bucket total, List<Bucket> perDay, List<Bucket> perUser, List<Bucket> perDomain,
                          long p95AiMs, long p95BackendMs) {}

    public record ServiceStatus(String key, String name, String address, boolean up, LocalDateTime checkedAt,
                                LocalDateTime lastResponse, Long responseMs, String detail, Long serviceId) {}

    public record BackendServiceRequest(@NotBlank @Size(max = 100) String name, @NotNull BackendServiceType type,
                                        @NotNull Long domainId, @NotBlank @Size(max = 500) String endpointUrl,
                                        @NotBlank @Size(max = 500) String healthUrl, @NotNull @Min(1) @Max(65535) Integer port) {}

    public record BackendServiceInfo(Long id, String name, BackendServiceType type, Long domainId, String domainName,
                                     String endpointUrl, String healthUrl, Integer port, String endpoint, String health,
                                     String createdBy, LocalDateTime createdTimestamp,
                                     String updatedBy, LocalDateTime updatedTimestamp) {}
}
