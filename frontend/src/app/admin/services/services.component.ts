import {Component, computed, inject, OnInit, signal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {FormsModule} from '@angular/forms';
import {V6OtherComponentsModule} from '@v6/v6-other-components';
import {forkJoin, interval} from 'rxjs';
import {BackendService, BackendServiceRequest, BackendServiceType, DomainInfo, ServiceStatus} from '../../model/admin-model';
import {BbhDatePipe} from '../../pipes/bbh-date-pipe';
import {DurationPipe} from '../../pipes/duration-pipe';
import {AdminApiService} from '../../services/admin-api.service';
import {NotificationService} from '../../services/notification-service';
import {apiErrorDetail} from '../../shared/format';
import {ModalComponent} from '../../shared/modal/modal.component';

export const REFRESH_INTERVAL_MS = 30_000;
export const DEFAULT_HEALTH_PATH = '/actuator/health';
export const HIGHEST_PORT = 65_535;

export interface ServiceTypeOption {
    value: BackendServiceType;
    label: string;
    description: string;
}

export const SERVICE_TYPES: ServiceTypeOption[] = [
    {value: 'SQL', label: 'SQL data service', description: 'Receives the SQL that AI Lab generates and answers with rows, like the KDB service.'},
    {value: 'IDF', label: 'IDF service', description: 'Receives the prepared SPARQL queries of the domain and provides the terms of the DLP dictionary.'},
];

export interface ServiceForm {
    id?: number;
    name: string;
    type: BackendServiceType;
    domainId: number | null;
    endpointUrl: string;
    healthUrl: string;
    port: number | null;
}

export interface RegisteredService {
    service: BackendService;
    status?: ServiceStatus;
    position: number;
    servicesOfTheDomain: number;
}

const ORDINALS = ['first', 'second', 'third', 'fourth', 'fifth'];

@Component({
    selector: 'app-services',
    imports: [FormsModule, V6OtherComponentsModule, BbhDatePipe, DurationPipe, ModalComponent],
    templateUrl: './services.component.html',
    styleUrl: './services.component.css',
})
export class ServicesComponent implements OnInit {
    private readonly api = inject(AdminApiService);
    private readonly notifications = inject(NotificationService);

    readonly types = SERVICE_TYPES;
    readonly highestPort = HIGHEST_PORT;

    readonly services = signal<ServiceStatus[]>([]);
    readonly registered = signal<BackendService[]>([]);
    readonly domains = signal<DomainInfo[]>([]);
    readonly loading = signal(false);
    readonly readFailure = signal<string | undefined>(undefined);
    readonly form = signal<ServiceForm | undefined>(undefined);
    readonly formFailure = signal<string | undefined>(undefined);
    readonly removalCandidateId = signal<number | undefined>(undefined);
    readonly busy = signal(false);

    readonly notResponding = computed(() => this.services().filter(service => !service.up).length);
    readonly checkedAt = computed(() => this.services()[0]?.checkedAt);
    readonly summary = computed(() => {
        const total = this.services().length;
        const notResponding = this.notResponding();
        if (notResponding === 0) {
            return `All ${total} services are up and running.`;
        }
        return `${notResponding} of ${total} services ${notResponding === 1 ? 'is' : 'are'} not responding.`;
    });
    readonly registeredServices = computed<RegisteredService[]>(() => {
        const services = this.registered();
        return services.map(service => {
            const sameDomainAndType = services.filter(other => other.domainId === service.domainId && other.type === service.type);
            return {
                service,
                status: this.services().find(status => status.serviceId === service.id),
                position: sameDomainAndType.indexOf(service) + 1,
                servicesOfTheDomain: sameDomainAndType.length,
            };
        });
    });
    readonly platform = computed(() => this.services().filter(status => status.serviceId === null || status.serviceId === undefined));
    readonly formComplete = computed(() => {
        const form = this.form();
        return !!form && !!form.name.trim() && form.domainId !== null && !!form.endpointUrl.trim() && !!form.healthUrl.trim()
            && Number.isInteger(form.port) && (form.port ?? 0) >= 1 && (form.port ?? 0) <= HIGHEST_PORT;
    });
    readonly selectedType = computed(() => SERVICE_TYPES.find(type => type.value === this.form()?.type));

    constructor() {
        interval(REFRESH_INTERVAL_MS).pipe(takeUntilDestroyed()).subscribe(() => this.refresh());
    }

    ngOnInit(): void {
        this.refresh();
        this.loadDomains();
    }

    refresh(): void {
        this.loading.set(true);
        forkJoin({statuses: this.api.services(), registered: this.api.backendServices()}).subscribe({
            next: ({statuses, registered}) => {
                this.services.set(statuses);
                this.registered.set(registered);
                this.readFailure.set(undefined);
                this.loading.set(false);
            },
            error: failure => {
                this.readFailure.set(apiErrorDetail(failure, 'The status of the services could not be read.'));
                this.loading.set(false);
            },
        });
    }

    typeLabel(type: BackendServiceType): string {
        return SERVICE_TYPES.find(option => option.value === type)?.label ?? type;
    }

    order(row: RegisteredService): string {
        if (row.servicesOfTheDomain === 1) {
            return 'The only service of its type in this domain';
        }
        const ordinal = ORDINALS[row.position - 1] ?? `number ${row.position}`;
        return `Asked ${ordinal} of ${row.servicesOfTheDomain}`;
    }

    startAdding(): void {
        this.formFailure.set(undefined);
        this.form.set({
            name: '', type: 'SQL', domainId: this.domains()[0]?.id ?? null, endpointUrl: '', healthUrl: DEFAULT_HEALTH_PATH, port: null,
        });
    }

    startEditing(service: BackendService): void {
        this.formFailure.set(undefined);
        this.removalCandidateId.set(undefined);
        this.form.set({
            id: service.id, name: service.name, type: service.type, domainId: service.domainId, endpointUrl: service.endpointUrl,
            healthUrl: service.healthUrl, port: service.port,
        });
    }

    updateForm(change: Partial<ServiceForm>): void {
        this.form.update(form => form && {...form, ...change});
    }

    formTitle(): string {
        const form = this.form();
        return form?.id === undefined ? 'Add service' : `Edit ${this.registered().find(service => service.id === form.id)?.name ?? 'service'}`;
    }

    save(): void {
        const form = this.form();
        if (!form || !this.formComplete()) {
            return;
        }
        const request: BackendServiceRequest = {
            name: form.name.trim(), type: form.type, domainId: form.domainId as number, endpointUrl: form.endpointUrl.trim(),
            healthUrl: form.healthUrl.trim(), port: form.port as number,
        };
        this.busy.set(true);
        this.formFailure.set(undefined);
        const saving = form.id === undefined ? this.api.addBackendService(request) : this.api.editBackendService(form.id, request);
        saving.subscribe({
            next: () => {
                this.busy.set(false);
                this.form.set(undefined);
                this.refresh();
            },
            error: failure => {
                this.busy.set(false);
                this.formFailure.set(apiErrorDetail(failure, 'The service could not be saved.'));
            },
        });
    }

    remove(service: BackendService): void {
        this.busy.set(true);
        this.api.deleteBackendService(service.id).subscribe({
            next: () => {
                this.busy.set(false);
                this.removalCandidateId.set(undefined);
                this.refresh();
            },
            error: failure => {
                this.busy.set(false);
                this.removalCandidateId.set(undefined);
                this.notifications.notifyError('Services', apiErrorDetail(failure, 'The service could not be removed.'));
                this.refresh();
            },
        });
    }

    private loadDomains(): void {
        this.api.domains().subscribe({
            next: domains => this.domains.set(domains),
            error: failure => this.notifications.notifyError('Services', apiErrorDetail(failure, 'The domains could not be loaded.')),
        });
    }
}
