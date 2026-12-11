import {Component, computed, effect, inject, input, output, signal} from '@angular/core';
import {V6DetailsSummaryModule} from '@v6/v6-details-summary';
import {V6OtherComponentsModule} from '@v6/v6-other-components';
import {EventDetails, Hop, Stage, StageKey, StepDetails, StepStatus} from '../../model/admin-model';
import {BbhDatePipe} from '../../pipes/bbh-date-pipe';
import {DurationPipe} from '../../pipes/duration-pipe';
import {GpmApiService} from '../../services/gpm-api.service';
import {apiErrorDetail, formatClock, formatDuration} from '../../shared/format';
import {ModalComponent} from '../../shared/modal/modal.component';
import {EventPathComponent} from './event-path/event-path.component';
import {participantName, STATUS_LABELS} from './step-labels';

interface Fact {
    label: string;
    value: string;
}

interface Subject {
    title: string;
    caption: string;
    status: StepStatus;
    facts: Fact[];
    note: string | null;
    error: string | null;
    details: StepDetails;
    sqlHeading: string;
    answerHeading: string;
    notReached: string;
}

const UNSUCCESSFUL: StepStatus[] = ['FAILED', 'REJECTED'];

const SQL_HEADINGS: Record<StageKey, string> = {gui: 'SQL', ai: 'Generated SQL', backend: 'Executed query'};

const ANSWER_HEADINGS: Record<StageKey, string> = {
    gui: 'Message shown to the user',
    ai: 'Answer of AI Lab',
    backend: 'Answer of the data service',
};

const NOT_MEASURED = 'Not measured';

const sourceOf = (timed: Hop): string => timed.reported ? 'reported by the data service' : 'measured by the GUI server';

const spanLength = (timed: Hop): number => timed.step - (timed.timedFromStep ?? timed.step);

const enclosingSpan = (hop: Hop, path: Hop[]): Hop | undefined => path
    .filter(timed => timed.durationMs !== null && timed.timedFromStep !== null
        && timed.timedFromStep <= hop.step && hop.step < timed.step)
    .sort((first, second) => spanLength(first) - spanLength(second))[0];

const timeOf = (hop: Hop, path: Hop[]): string => {
    if (hop.durationMs !== null) {
        const duration = `${formatDuration(hop.durationMs)}, ${sourceOf(hop)}`;
        return hop.timedFromStep === hop.step ? duration : `${duration} from step ${hop.timedFromStep} to this step`;
    }
    const span = enclosingSpan(hop, path);
    return span ? `Part of the ${formatDuration(span.durationMs)} ${sourceOf(span)} at step ${span.step}` : NOT_MEASURED;
};

const clockOf = (label: string, isoDateTime: string | null): Fact[] =>
    isoDateTime ? [{label, value: formatClock(isoDateTime)}] : [];

const traceOf = (details: StepDetails): Fact[] => details.traceId ? [{label: 'Trace ID', value: details.traceId}] : [];

@Component({
    selector: 'app-event-details',
    imports: [V6DetailsSummaryModule, V6OtherComponentsModule, ModalComponent, DurationPipe, EventPathComponent],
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
    readonly highlightedStep = signal<number | undefined>(undefined);
    readonly statusLabels = STATUS_LABELS;

    readonly highlightedStage = computed(() =>
        this.details()?.stages.find(stage => stage.key === this.highlightedStageKey()));

    readonly subject = computed<Subject | undefined>(() => {
        const details = this.details();
        const hop = details?.path.find(candidate => candidate.step === this.highlightedStep());
        const stage = this.highlightedStage();
        return details && hop ? this.describeStep(hop, details) : stage && this.describeStage(stage);
    });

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
        this.highlightedStep.set(undefined);
    }

    highlightStep(hop: Hop): void {
        this.highlightedStageKey.set(hop.stage);
        this.highlightedStep.set(hop.step);
    }

    metadataEntries(details: StepDetails): [string, string | number | null][] {
        return Object.entries(details.metadata ?? {});
    }

    private describeStage(stage: Stage): Subject {
        return {
            title: stage.name,
            caption: 'Everything this stage received and returned',
            status: stage.status,
            facts: [
                ...clockOf('Started at', stage.startedAt),
                {label: 'Time', value: stage.durationMs === null ? NOT_MEASURED : formatDuration(stage.durationMs)},
                ...traceOf(stage.details),
            ],
            note: null,
            error: stage.error,
            details: stage.details,
            sqlHeading: SQL_HEADINGS[stage.key],
            answerHeading: ANSWER_HEADINGS[stage.key],
            notReached: 'The request stopped before this stage.',
        };
    }

    private describeStep(hop: Hop, event: EventDetails): Subject {
        const nameOf = (key: string): string => participantName(event.participants.find(participant => participant.key === key)!);
        return {
            title: `Step ${hop.step} · ${hop.from === hop.to ? nameOf(hop.from) : `${nameOf(hop.from)} → ${nameOf(hop.to)}`}`,
            caption: hop.label,
            status: hop.status,
            facts: [
                ...clockOf(hop.from === hop.to ? 'Started at' : 'At', hop.at),
                ...(hop.status === 'SKIPPED' ? [] : [{label: 'Time', value: timeOf(hop, event.path)}]),
                ...traceOf(hop.details),
            ],
            note: hop.note,
            error: hop.error,
            details: hop.details,
            sqlHeading: SQL_HEADINGS[hop.stage],
            answerHeading: ANSWER_HEADINGS[hop.stage],
            notReached: 'The request stopped before this step.',
        };
    }

    private load(eventId: number): void {
        this.details.set(undefined);
        this.loadFailure.set(undefined);
        this.highlightedStep.set(undefined);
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
