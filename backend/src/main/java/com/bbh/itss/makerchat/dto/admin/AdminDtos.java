package com.bbh.itss.makerchat.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AdminDtos {
    public record Access(String lanId, boolean admin, boolean gpm, boolean disabled) {}

    public record DomainInfo(Long id, String name, Long activeVersion, String backend) {}

    public record PromptVersion(Long id, Long domainId, Long version, String prompt, boolean active, boolean used,
                                String createdBy, LocalDateTime createdTimestamp,
                                String updatedBy, LocalDateTime updatedTimestamp) {}

    public record PromptRequest(@NotBlank String prompt, boolean activate) {}

    public record UserInfo(Long id, String lanId, String name, List<String> permissions, boolean disabled) {}

    public record UserRequest(@NotBlank String lanId, String name, List<String> permissions, boolean disabled) {}

    public record RoleInfo(Long id, String role, Long configId) {}

    public record RoleRequest(@NotBlank String role, @NotNull Long configId) {}

    public record EventRow(Long eventId, String lanId, LocalDateTime requestTimestamp, String promptStart,
                           Long domainId, boolean failed, Long durationMs) {}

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
                          long p95AiMs, long p95BackendMs, List<EventRow> recentFailures) {}
}
