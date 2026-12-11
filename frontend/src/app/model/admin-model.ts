export interface Access {
    lanId: string;
    admin: boolean;
    gpm: boolean;
    disabled: boolean;
}

export interface DomainInfo {
    id: number;
    name: string;
    activeVersion: number | null;
    backend: string | null;
}

export interface PromptVersion {
    id: number;
    domainId: number;
    version: number;
    prompt: string;
    active: boolean;
    used: boolean;
    createdBy: string | null;
    createdTimestamp: string | null;
    updatedBy: string | null;
    updatedTimestamp: string | null;
}

export interface PromptRequest {
    prompt: string;
    activate: boolean;
}

export interface AdminUser {
    id: number;
    lanId: string;
    name: string | null;
    permissions: string[];
    disabled: boolean;
}

export type AdminUserRequest = Omit<AdminUser, 'id'>;

export interface RoleMapping {
    id: number;
    role: string;
    configId: number;
}

export type RoleMappingRequest = Omit<RoleMapping, 'id'>;

export interface EventRow {
    eventId: number;
    lanId: string | null;
    requestTimestamp: string;
    promptStart: string | null;
    domainId: number | null;
    failed: boolean;
    durationMs: number | null;
}

export interface EventPage {
    content: EventRow[];
    totalElements: number;
}

export type StageKey = 'gui' | 'ai' | 'backend';

export type StepStatus = 'SUCCESS' | 'FAILED' | 'REJECTED' | 'SKIPPED' | 'UNKNOWN';

export interface StepDetails {
    metadata?: Record<string, string | number | null>;
    prompt?: string;
    sql?: string;
    answer?: string;
    columns?: string[];
    rows?: string[][];
    totalRows?: number;
    executedKdbSql?: string;
    serviceDurationMs?: number;
    connectionMs?: number;
    traceId?: string;
    raw?: string;
}

export interface Stage {
    key: StageKey;
    name: string;
    status: StepStatus;
    startedAt: string | null;
    durationMs: number | null;
    error: string | null;
    details: StepDetails;
}

export interface Participant {
    key: string;
    name: string;
    role: string | null;
}

export interface Hop {
    step: number;
    stage: StageKey;
    from: string;
    to: string;
    label: string;
    status: StepStatus;
    at: string | null;
    durationMs: number | null;
    timedFromStep: number | null;
    reported: boolean;
    note: string | null;
    error: string | null;
    details: StepDetails;
}

export interface EventDetails {
    event: EventRow;
    stages: Stage[];
    participants: Participant[];
    path: Hop[];
}

export interface Bucket {
    key: string;
    prompts: number;
    failures: number;
    failurePct: number;
    p95Ms: number;
}

export interface Metrics {
    total: Bucket;
    perDay: Bucket[];
    perUser: Bucket[];
    perDomain: Bucket[];
    p95AiMs: number;
    p95BackendMs: number;
    recentFailures: EventRow[];
}

export interface EventQuery {
    lanId: string;
    prompt: string;
    from: Date;
    to: Date;
    failedOnly: boolean;
    page: number;
    size: number;
    sort: EventSort;
    descending: boolean;
}

export type EventSort = 'requestTimestamp' | 'lanId' | 'promptStart' | 'domainId' | 'durationMs';
