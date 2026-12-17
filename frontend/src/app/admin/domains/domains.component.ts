import {Component, computed, inject, OnInit, signal} from '@angular/core';
import {FormsModule} from '@angular/forms';
import {V6OtherComponentsModule, V6TooltipModule} from '@v6/v6-other-components';
import {Observable} from 'rxjs';
import {DomainInfo} from '../../model/admin-model';
import {BbhDatePipe} from '../../pipes/bbh-date-pipe';
import {AdminApiService} from '../../services/admin-api.service';
import {NotificationService} from '../../services/notification-service';
import {apiErrorDetail} from '../../shared/format';
import {ModalComponent} from '../../shared/modal/modal.component';

export const LONGEST_NAME = 255;
export const DELETION_REFUSAL = 'A domain with prompts cannot be deleted. Disable it instead.';

export interface DomainForm {
    id?: number;
    name: string;
    enabled: boolean;
}

export type PendingAction = 'disable' | 'delete';

export interface PendingChange {
    domainId: number;
    action: PendingAction;
}

@Component({
    selector: 'app-domains',
    imports: [FormsModule, V6OtherComponentsModule, V6TooltipModule, BbhDatePipe, ModalComponent],
    templateUrl: './domains.component.html',
    styleUrl: './domains.component.css',
})
export class DomainsComponent implements OnInit {
    private readonly api = inject(AdminApiService);
    private readonly notifications = inject(NotificationService);

    readonly longestName = LONGEST_NAME;
    readonly deletionRefusal = DELETION_REFUSAL;

    readonly domains = signal<DomainInfo[]>([]);
    readonly loading = signal(false);
    readonly readFailure = signal<string | undefined>(undefined);
    readonly form = signal<DomainForm | undefined>(undefined);
    readonly formFailure = signal<string | undefined>(undefined);
    readonly pending = signal<PendingChange | undefined>(undefined);
    readonly busy = signal(false);

    readonly disabledCount = computed(() => this.domains().filter(domain => !domain.enabled).length);
    readonly summary = computed(() => {
        const total = this.domains().length;
        const disabled = this.disabledCount();
        const offered = `${total - disabled} of ${total} ${total === 1 ? 'domain is' : 'domains are'} offered in the chat.`;
        return disabled === 0 ? offered : `${offered} ${disabled} ${disabled === 1 ? 'is' : 'are'} disabled.`;
    });
    readonly formComplete = computed(() => !!this.form()?.name.trim());

    ngOnInit(): void {
        this.refresh();
    }

    refresh(): void {
        this.loading.set(true);
        this.api.domains().subscribe({
            next: domains => {
                this.domains.set(domains);
                this.readFailure.set(undefined);
                this.loading.set(false);
            },
            error: failure => {
                this.readFailure.set(apiErrorDetail(failure, 'The domains could not be read.'));
                this.loading.set(false);
            },
        });
    }

    promptCount(domain: DomainInfo): string {
        return `${domain.prompts} ${domain.prompts === 1 ? 'prompt' : 'prompts'} in total`;
    }

    versionCount(domain: DomainInfo): string {
        return `${domain.promptVersions} ${domain.promptVersions === 1 ? 'version' : 'versions'}`;
    }

    isPending(domain: DomainInfo, action: PendingAction): boolean {
        const pending = this.pending();
        return pending?.domainId === domain.id && pending.action === action;
    }

    ask(domain: DomainInfo, action: PendingAction): void {
        this.pending.set({domainId: domain.id, action});
    }

    startAdding(): void {
        this.formFailure.set(undefined);
        this.pending.set(undefined);
        this.form.set({name: '', enabled: true});
    }

    startEditing(domain: DomainInfo): void {
        this.formFailure.set(undefined);
        this.pending.set(undefined);
        this.form.set({id: domain.id, name: domain.name, enabled: domain.enabled});
    }

    updateForm(change: Partial<DomainForm>): void {
        this.form.update(form => form && {...form, ...change});
    }

    formTitle(): string {
        const form = this.form();
        return form?.id === undefined ? 'Add domain' : `Edit ${this.domains().find(domain => domain.id === form.id)?.name ?? 'domain'}`;
    }

    save(): void {
        const form = this.form();
        if (!form || !this.formComplete()) {
            return;
        }
        const request = {name: form.name.trim(), enabled: form.enabled};
        this.busy.set(true);
        this.formFailure.set(undefined);
        const saving = form.id === undefined ? this.api.addDomain(request) : this.api.editDomain(form.id, request);
        saving.subscribe({
            next: () => {
                this.busy.set(false);
                this.form.set(undefined);
                this.refresh();
            },
            error: failure => {
                this.busy.set(false);
                this.formFailure.set(apiErrorDetail(failure, 'The domain could not be saved.'));
            },
        });
    }

    setEnabled(domain: DomainInfo, enabled: boolean): void {
        this.run(this.api.editDomain(domain.id, {name: domain.name, enabled}),
            `The domain could not be ${enabled ? 'enabled' : 'disabled'}.`);
    }

    remove(domain: DomainInfo): void {
        this.run(this.api.deleteDomain(domain.id), 'The domain could not be deleted.');
    }

    private run(change: Observable<unknown>, failureMessage: string): void {
        this.busy.set(true);
        change.subscribe({
            next: () => this.finished(),
            error: failure => {
                this.notifications.notifyError('Domains', apiErrorDetail(failure, failureMessage));
                this.finished();
            },
        });
    }

    private finished(): void {
        this.busy.set(false);
        this.pending.set(undefined);
        this.refresh();
    }
}
