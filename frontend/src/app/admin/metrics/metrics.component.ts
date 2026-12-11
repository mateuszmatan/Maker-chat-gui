import {Component, computed, inject, OnInit, signal, WritableSignal} from '@angular/core';
import {V6DetailsSummaryModule} from '@v6/v6-details-summary';
import {V6OtherComponentsModule} from '@v6/v6-other-components';
import {Metrics} from '../../model/admin-model';
import {BbhDatePipe} from '../../pipes/bbh-date-pipe';
import {AdminApiService} from '../../services/admin-api.service';
import {NotificationService} from '../../services/notification-service';
import {apiErrorDetail, daysAgo, formatDay, formatDuration, formatPercent, parseIsoDay} from '../../shared/format';
import {BucketTableComponent} from './bucket-table.component';

const DEFAULT_PERIOD_DAYS = 30;

@Component({
    selector: 'app-metrics',
    imports: [V6DetailsSummaryModule, V6OtherComponentsModule, BucketTableComponent],
    templateUrl: './metrics.component.html',
    styleUrl: './metrics.component.css',
})
export class MetricsComponent implements OnInit {
    private readonly api = inject(AdminApiService);
    private readonly notifications = inject(NotificationService);
    private readonly dates = new BbhDatePipe();

    readonly from = signal(daysAgo(DEFAULT_PERIOD_DAYS - 1));
    readonly to = signal(daysAgo(0));
    readonly metrics = signal<Metrics | undefined>(undefined);
    private readonly loadedFrom = signal(this.from());
    private readonly loadedTo = signal(this.to());
    readonly domainNames = signal<Record<string, string>>({});
    readonly loading = signal(false);
    readonly periodIsValid = computed(() => this.from().getTime() <= this.to().getTime());

    readonly summary = computed(() => {
        const metrics = this.metrics();
        return metrics && {
            firstRow: [
                {label: 'Prompts', value: String(metrics.total.prompts)},
                {label: 'Failed requests', value: String(metrics.total.failures)},
                {label: 'Failure rate', value: formatPercent(metrics.total.failurePct)},
                {label: 'p95 response time', value: formatDuration(metrics.total.p95Ms)},
            ],
            secondRow: [
                {label: 'p95 AI Lab', value: formatDuration(metrics.p95AiMs)},
                {label: 'p95 data service', value: formatDuration(metrics.p95BackendMs)},
                {label: 'Users', value: String(metrics.perUser.length)},
                {label: 'Domains', value: String(metrics.perDomain.length)},
                {label: 'Period', value: `${formatDay(this.loadedFrom())} to ${formatDay(this.loadedTo())}`},
            ],
        };
    });

    readonly newestDaysFirst = computed(() => [...this.metrics()?.perDay ?? []].reverse());
    readonly dayNames = computed(() => Object.fromEntries(
        (this.metrics()?.perDay ?? []).map(day => [day.key, formatDay(parseIsoDay(day.key))])));

    readonly recentFailures = computed(() => (this.metrics()?.recentFailures ?? []).map(failure => ({
        header: `${this.dates.transform(new Date(failure.requestTimestamp))} · ${failure.lanId ?? 'unknown user'}`,
        content: failure.promptStart ?? '',
        url: `/gpm?eventId=${failure.eventId}`,
    })));

    ngOnInit(): void {
        this.api.domains().subscribe({
            next: domains => this.domainNames.set(Object.fromEntries(domains.map(domain => [String(domain.id), domain.name]))),
            error: () => this.domainNames.set({}),
        });
        this.load();
    }

    pick(date: WritableSignal<Date>, picked: unknown): void {
        if (picked instanceof Date) {
            date.set(picked);
        }
    }

    load(): void {
        if (!this.periodIsValid()) {
            return;
        }
        const from = this.from();
        const to = this.to();
        this.loading.set(true);
        this.api.metrics(from, to).subscribe({
            next: metrics => {
                this.loadedFrom.set(from);
                this.loadedTo.set(to);
                this.metrics.set(metrics);
                this.loading.set(false);
            },
            error: failure => {
                this.loading.set(false);
                this.notifications.notifyError('Metrics', apiErrorDetail(failure, 'The metrics could not be loaded.'));
            },
        });
    }
}
