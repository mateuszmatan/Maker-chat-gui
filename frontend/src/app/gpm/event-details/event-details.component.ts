import {Component, computed, effect, inject, input, output, signal} from '@angular/core';
import {V6DetailsSummaryModule} from '@v6/v6-details-summary';
import {V6OtherComponentsModule} from '@v6/v6-other-components';
import {EventDetails, Stage, StageKey, StageStatus} from '../../model/admin-model';
import {BbhDatePipe} from '../../pipes/bbh-date-pipe';
import {DurationPipe} from '../../pipes/duration-pipe';
import {GpmApiService} from '../../services/gpm-api.service';
import {apiErrorDetail, formatDuration} from '../../shared/format';
import {ModalComponent} from '../../shared/modal/modal.component';

const STATUS_LABELS: Record<StageStatus, string> = {
    SUCCESS: 'Success',
    FAILED: 'Failed',
    REJECTED: 'Rejected',
    SKIPPED: 'Not reached',
};

const UNSUCCESSFUL: StageStatus[] = ['FAILED', 'REJECTED'];

@Component({
    selector: 'app-event-details',
    imports: [V6DetailsSummaryModule, V6OtherComponentsModule, ModalComponent, DurationPipe],
    templateUrl: './event-details.component.html',
    styleUrl: './event-details.component.css',
})
export class EventDetailsComponent {
    private readonly api = inject(GpmApiService);
    private readonly dates = new BbhDatePipe();

    readonly eventId = input.required<number>();
    readonly closed = output<void>();

    readonly details = signal<EventDetails | undefined>(undefined);
    readonly loadFailure = signal<string | undefined>(undefined);
    readonly highlightedStageKey = signal<StageKey | undefined>(undefined);
    readonly statusLabels = STATUS_LABELS;

    readonly highlightedStage = computed(() =>
        this.details()?.stages.find(stage => stage.key === this.highlightedStageKey()));

    readonly summary = computed(() => {
        const details = this.details();
        const metadata = details?.stages.find(stage => stage.key === 'gui')?.details.metadata ?? {};
        return details && {
            firstRow: [
                {label: 'LAN ID', value: details.event.lanId ?? '–'},
                {label: 'Date and time', value: this.dates.transform(new Date(details.event.requestTimestamp), true)},
                {label: 'Result', value: details.event.failed ? 'Failed' : 'Success'},
                {label: 'Total time', value: formatDuration(details.event.durationMs)},
            ],
            secondRow: [
                {label: 'Prompt', value: details.event.promptStart ?? '', truncate: true},
                {label: 'Domain ID', value: String(details.event.domainId ?? '–')},
                {label: 'Prompt version', value: String(metadata['promptVersion'] ?? '–')},
                {label: 'Request ID', value: String(metadata['requestId'] ?? '–'), truncate: true},
            ],
        };
    });

    constructor() {
        effect(() => this.load(this.eventId()));
    }

    highlight(stage: Stage): void {
        this.highlightedStageKey.set(stage.key);
    }

    metadataEntries(stage: Stage): [string, string | number | null][] {
        return Object.entries(stage.details.metadata ?? {});
    }

    private load(eventId: number): void {
        this.details.set(undefined);
        this.loadFailure.set(undefined);
        this.api.details(eventId).subscribe({
            next: details => {
                this.details.set(details);
                this.highlightedStageKey.set(this.stageToExplain(details.stages)?.key);
            },
            error: failure => this.loadFailure.set(apiErrorDetail(failure, `Event ${eventId} could not be loaded.`)),
        });
    }

    private stageToExplain(stages: Stage[]): Stage | undefined {
        return stages.find(stage => UNSUCCESSFUL.includes(stage.status)) ?? stages[stages.length - 1];
    }
}
