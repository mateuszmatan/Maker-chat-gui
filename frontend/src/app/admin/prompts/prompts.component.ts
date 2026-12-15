import {HttpStatusCode} from '@angular/common/http';
import {Component, computed, inject, OnInit, signal} from '@angular/core';
import {FormsModule} from '@angular/forms';
import {V6OtherComponentsModule, V6TooltipModule} from '@v6/v6-other-components';
import {Observable} from 'rxjs';
import {DomainInfo, PromptVersion} from '../../model/admin-model';
import {BbhDatePipe} from '../../pipes/bbh-date-pipe';
import {AdminApiService} from '../../services/admin-api.service';
import {NotificationService} from '../../services/notification-service';
import {apiErrorDetail} from '../../shared/format';
import {ModalComponent} from '../../shared/modal/modal.component';

interface PromptEditor {
    versionId?: number;
    prompt: string;
    activate: boolean;
}

interface HistoryEntry {
    id: string;
    date: string;
    description: string;
}

@Component({
    selector: 'app-prompts',
    imports: [FormsModule, BbhDatePipe, ModalComponent, V6OtherComponentsModule, V6TooltipModule],
    templateUrl: './prompts.component.html',
    styleUrl: './prompts.component.css',
})
export class PromptsComponent implements OnInit {
    private readonly api = inject(AdminApiService);
    private readonly notifications = inject(NotificationService);
    private readonly dates = new BbhDatePipe();

    readonly domains = signal<DomainInfo[]>([]);
    readonly selectedDomainId = signal<number | undefined>(undefined);
    readonly versions = signal<PromptVersion[]>([]);
    readonly editor = signal<PromptEditor | undefined>(undefined);
    readonly expandedVersionId = signal<number | undefined>(undefined);
    readonly deletionCandidateId = signal<number | undefined>(undefined);
    readonly busy = signal(false);

    readonly selectedDomain = computed(() => this.domains().find(domain => domain.id === this.selectedDomainId()));
    readonly activeVersion = computed(() => this.versions().find(version => version.active));
    readonly editedVersion = computed(() => this.versions().find(version => version.id === this.editor()?.versionId));
    readonly editedInPlace = computed(() => this.editedVersion()?.used === false);
    readonly history = computed(() => this.versions()
        .flatMap(version => this.historyOf(version))
        .sort((earlier, later) => later.date.localeCompare(earlier.date))
        .map(entry => ({...entry, date: this.dates.transform(new Date(entry.date))})));

    ngOnInit(): void {
        this.loadDomains();
    }

    selectDomain(domain: DomainInfo): void {
        this.selectedDomainId.set(domain.id);
        this.expandedVersionId.set(undefined);
        this.deletionCandidateId.set(undefined);
        this.loadVersions();
    }

    startNewVersion(): void {
        const active = this.activeVersion();
        this.editor.set({prompt: active?.prompt ?? '', activate: !active});
    }

    startEditing(version: PromptVersion): void {
        this.editor.set({versionId: version.id, prompt: version.prompt ?? '', activate: version.used && version.active});
    }

    updateEditor(change: Partial<PromptEditor>): void {
        this.editor.update(editor => editor && {...editor, ...change});
    }

    editorTitle(): string {
        const edited = this.editedVersion();
        if (!edited) {
            return `New prompt version for ${this.selectedDomain()?.name ?? 'the domain'}`;
        }
        return edited.used ? `New prompt version based on version ${edited.version}` : `Edit prompt version ${edited.version}`;
    }

    deletionRefusal(version: PromptVersion): string | undefined {
        if (version.used) {
            return 'A version that has been used by requests cannot be deleted.';
        }
        return version.active ? 'The active version cannot be deleted. Activate another version first.' : undefined;
    }

    save(): void {
        const editor = this.editor();
        const domainId = this.selectedDomainId();
        if (!editor || domainId === undefined || !editor.prompt.trim()) {
            return;
        }
        const request = {prompt: editor.prompt, activate: editor.activate};
        const edited = this.editedVersion();
        this.run(edited && !edited.used ? this.api.editPrompt(edited.id, request) : this.api.addPrompt(domainId, request),
            'The prompt could not be saved.', () => this.editor.set(undefined));
    }

    activate(version: PromptVersion): void {
        this.run(this.api.activatePrompt(version.id), 'The prompt version could not be activated.');
    }

    remove(version: PromptVersion): void {
        this.run(this.api.deletePrompt(version.id), 'The prompt version could not be deleted.',
            () => this.deletionCandidateId.set(undefined));
    }

    toggleExpanded(version: PromptVersion): void {
        this.expandedVersionId.update(expanded => expanded === version.id ? undefined : version.id);
    }

    private run(change: Observable<unknown>, failureMessage: string, afterSuccess: () => void = () => undefined): void {
        this.busy.set(true);
        change.subscribe({
            next: () => {
                this.busy.set(false);
                afterSuccess();
                this.loadDomains();
            },
            error: failure => {
                this.busy.set(false);
                this.notifications.notifyError('Prompt versions', apiErrorDetail(failure, failureMessage));
                if (failure.status === HttpStatusCode.Conflict) {
                    this.deletionCandidateId.set(undefined);
                    this.loadDomains();
                }
            },
        });
    }

    private loadDomains(): void {
        this.api.domains().subscribe({
            next: domains => {
                this.domains.set(domains);
                if (!this.selectedDomain() && domains.length) {
                    this.selectedDomainId.set(domains[0].id);
                }
                this.loadVersions();
            },
            error: failure => this.notifications.notifyError('Prompt versions',
                apiErrorDetail(failure, 'The domains could not be loaded.')),
        });
    }

    private loadVersions(): void {
        const domainId = this.selectedDomainId();
        if (domainId === undefined) {
            this.versions.set([]);
            return;
        }
        this.api.promptVersions(domainId).subscribe({
            next: versions => this.versions.set(versions),
            error: failure => this.notifications.notifyError('Prompt versions',
                apiErrorDetail(failure, 'The prompt versions could not be loaded.')),
        });
    }

    private historyOf(version: PromptVersion): HistoryEntry[] {
        const created = version.createdTimestamp ? [{
            id: `${version.id}-created`,
            date: version.createdTimestamp,
            description: `Version ${version.version} created by ${version.createdBy ?? 'unknown'}`,
        }] : [];
        const changed = version.updatedTimestamp && version.updatedBy ? [{
            id: `${version.id}-changed`,
            date: version.updatedTimestamp,
            description: `Version ${version.version} changed by ${version.updatedBy}`,
        }] : [];
        return [...created, ...changed];
    }
}
