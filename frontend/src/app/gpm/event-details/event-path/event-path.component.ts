import {Component, computed, input, output} from '@angular/core';
import {Hop, Participant, StageKey} from '../../../model/admin-model';
import {formatDuration} from '../../../shared/format';
import {participantName, STATUS_LABELS} from '../step-labels';

type Direction = 'forward' | 'back' | 'self';
type SpanPart = 'start' | 'middle' | 'end' | 'single';

interface PathRow {
    hop: Hop;
    direction: Direction;
    laneColumns: string;
    route: string;
    spanPart: SpanPart | undefined;
    measuredTime: string;
    reportedTime: string;
    outcome: string;
    description: string;
}

const isMeasuredSpan = (hop: Hop): boolean => hop.durationMs !== null && hop.timedFromStep !== null && !hop.reported;

const covers = (span: Hop, step: number): boolean => (span.timedFromStep ?? span.step) <= step && step <= span.step;

const spanPartOf = (span: Hop | undefined, step: number): SpanPart | undefined => {
    if (!span) {
        return undefined;
    }
    if (span.timedFromStep === span.step) {
        return 'single';
    }
    return step === span.timedFromStep ? 'start' : step === span.step ? 'end' : 'middle';
};

@Component({
    selector: 'app-event-path',
    templateUrl: './event-path.component.html',
    styleUrl: './event-path.component.css',
})
export class EventPathComponent {
    readonly participants = input.required<Participant[]>();
    readonly path = input.required<Hop[]>();
    readonly selectedStep = input<number>();
    readonly selectedStage = input<StageKey>();
    readonly stepSelected = output<Hop>();

    private readonly measuredSpans = computed(() => this.path().filter(isMeasuredSpan));

    readonly rows = computed<PathRow[]>(() => {
        const lanes = this.participants().map(participant => participant.key);
        const names = new Map(this.participants().map(participant => [participant.key, participantName(participant)]));
        return this.path().map(hop => {
            const from = lanes.indexOf(hop.from);
            const to = lanes.indexOf(hop.to);
            const direction: Direction = from === to ? 'self' : from < to ? 'forward' : 'back';
            const span = this.measuredSpans().find(candidate => covers(candidate, hop.step));
            const route = direction === 'self' ? `${names.get(hop.from)}` : `${names.get(hop.from)} → ${names.get(hop.to)}`;
            const measuredTime = span?.step === hop.step ? formatDuration(span.durationMs) : '';
            const reportedTime = hop.reported && hop.durationMs !== null ? formatDuration(hop.durationMs) : '';
            const outcome = hop.status === 'SUCCESS' ? '' : STATUS_LABELS[hop.status];
            return {
                hop, direction, route, measuredTime, reportedTime, outcome,
                laneColumns: direction === 'self' ? `${2 * from + 1} / ${2 * from + 3}`
                    : `${2 * Math.min(from, to) + 2} / ${2 * Math.max(from, to) + 2}`,
                spanPart: spanPartOf(span, hop.step),
                description: [`Step ${hop.step}`, route, hop.label, STATUS_LABELS[hop.status], measuredTime || reportedTime]
                    .filter(part => part).join('. '),
            };
        });
    });

    readonly stepsTimedWithSelection = computed(() => {
        const selected = this.selectedStep();
        const span = selected === undefined ? undefined : this.measuredSpans().find(candidate => covers(candidate, selected));
        return new Set(span ? this.path().filter(hop => covers(span, hop.step)).map(hop => hop.step) : []);
    });

    readonly participantsOfSelection = computed(() => {
        const selected = this.path().find(hop => hop.step === this.selectedStep());
        return new Set(selected ? [selected.from, selected.to] : []);
    });

    select(hop: Hop): void {
        this.stepSelected.emit(hop);
    }
}
