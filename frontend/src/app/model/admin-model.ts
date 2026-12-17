export interface Access {
    lanId: string;
    admin: boolean;
    gpm: boolean;
}

export interface DomainInfo {
    id: number;
    name: string;
    activeVersion: number | null;
    backend: string | null;
    enabled: boolean;
    promptVersions: number;
    prompts: number;
    lastPrompt: string | null;
    deletable: boolean;
    createdBy: string | null;
    createdTimestamp: string | null;
    updatedBy: string | null;
    updatedTimestamp: string | null;
}

export interface DomainRequest {
    name: string;
    enabled: boolean;
}

export interface PromptVersion {
    id: number;
    domainId: number;
    version: number;
    prompt: string | null;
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

export interface EventRow {
    eventId: number;
    lanId: string | null;
    requestTimestamp: string;
    promptStart: string | null;
    domainId: number | null;
    failed: boolean;
    durationMs: number | null;
    failure: string | null;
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
}

export interface ServiceStatus {
    key: string;
    name: string;
    address: string | null;
    up: boolean;
    checkedAt: string;
    lastResponse: string | null;
    responseMs: number | null;
    detail: string | null;
    serviceId: number | null;
}

export type BackendServiceType = 'SQL' | 'IDF';

export interface BackendService {
    id: number;
    name: string;
    type: BackendServiceType;
    domainId: number;
    domainName: string | null;
    endpointUrl: string;
    healthUrl: string;
    port: number;
    endpoint: string;
    health: string;
    createdBy: string | null;
    createdTimestamp: string | null;
    updatedBy: string | null;
    updatedTimestamp: string | null;
}

export interface BackendServiceRequest {
    name: string;
    type: BackendServiceType;
    domainId: number;
    endpointUrl: string;
    healthUrl: string;
    port: number;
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
