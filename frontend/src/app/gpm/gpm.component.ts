import {Component, computed, inject, OnInit, signal, WritableSignal} from '@angular/core';
import {toSignal} from '@angular/core/rxjs-interop';
import {FormsModule} from '@angular/forms';
import {ActivatedRoute, Router} from '@angular/router';
import {V6OtherComponentsModule} from '@v6/v6-other-components';
import {map} from 'rxjs/operators';
import {EventRow, EventSort, ServiceStatus} from '../model/admin-model';
import {BbhDatePipe} from '../pipes/bbh-date-pipe';
import {DurationPipe} from '../pipes/duration-pipe';
import {GpmApiService} from '../services/gpm-api.service';
import {NotificationService} from '../services/notification-service';
import {UserService} from '../services/user-service';
import {apiErrorDetail, daysAgo} from '../shared/format';
import {EventDetailsComponent} from './event-details/event-details.component';

const DEFAULT_PERIOD_DAYS = 30;
const DEFAULT_SORT: EventSort = 'requestTimestamp';
const EVENT_ID_PARAMETER = 'eventId';

interface SortableColumn {
    sort: EventSort;
    label: string;
}

@Component({
    selector: 'app-gpm',
    imports: [FormsModule, V6OtherComponentsModule, BbhDatePipe, DurationPipe, EventDetailsComponent],
    templateUrl: './gpm.component.html',
    styleUrl: './gpm.component.css',
})
export class GpmComponent implements OnInit {
    private readonly api = inject(GpmApiService);
    private readonly notifications = inject(NotificationService);
    private readonly router = inject(Router);
    private readonly route = inject(ActivatedRoute);

    readonly columns: SortableColumn[] = [
        {sort: 'requestTimestamp', label: 'Date and time'},
        {sort: 'lanId', label: 'LAN ID'},
        {sort: 'promptStart', label: 'Prompt'},
        {sort: 'domainId', label: 'Domain'},
    ];
    readonly pageSizes = [25, 50, 100];

    readonly lanId = signal('');
    readonly prompt = signal('');
    readonly failedOnly = signal(false);
    readonly from = signal(daysAgo(DEFAULT_PERIOD_DAYS - 1));
    readonly to = signal(daysAgo(0));
    readonly sort = signal<EventSort>(DEFAULT_SORT);
    readonly descending = signal(true);
    readonly page = signal(0);
    readonly size = signal(this.pageSizes[0]);

    readonly events = signal<EventRow[]>([]);
    readonly totalEvents = signal(0);
    readonly loading = signal(false);
    readonly services = signal<ServiceStatus[]>([]);
    readonly servicesNotResponding = computed(() => this.services().filter(service => !service.up));

    readonly firstRow = computed(() => this.totalEvents() === 0 ? 0 : this.page() * this.size() + 1);
    readonly lastRow = computed(() => Math.min(this.totalEvents(), (this.page() + 1) * this.size()));
    readonly isLastPage = computed(() => this.lastRow() >= this.totalEvents());
    readonly periodIsValid = computed(() => this.from().getTime() <= this.to().getTime());

    readonly openedEventId = toSignal(this.route.queryParamMap.pipe(map(parameters => {
        const eventId = Number(parameters.get(EVENT_ID_PARAMETER));
        return Number.isInteger(eventId) && eventId > 0 ? eventId : undefined;
    })));

    private readonly domainNames = toSignal(inject(UserService).userData$.pipe(
        map(user => new Map(user.domains.map(domain => [domain.id, domain.name])))), {initialValue: new Map<number, string>()});

    ngOnInit(): void {
        this.load();
    }

    domainName(domainId: number | null): string {
        return domainId === null ? '–' : this.domainNames().get(domainId) ?? `Domain ${domainId}`;
    }

    pick(date: WritableSignal<Date>, picked: unknown): void {
        if (picked instanceof Date) {
            date.set(picked);
        }
    }

    search(): void {
        this.goToPage(0);
    }

    goToPage(page: number): void {
        this.page.set(page);
        this.load();
    }

    reset(): void {
        this.lanId.set('');
        this.prompt.set('');
        this.failedOnly.set(false);
        this.from.set(daysAgo(DEFAULT_PERIOD_DAYS - 1));
        this.to.set(daysAgo(0));
        this.search();
    }

    sortBy(column: EventSort): void {
        if (this.sort() === column) {
            this.descending.update(descending => !descending);
        } else {
            this.sort.set(column);
            this.descending.set(column === DEFAULT_SORT || column === 'durationMs');
        }
        this.goToPage(0);
    }

    ariaSort(column: EventSort): 'ascending' | 'descending' | 'none' {
        return this.sort() !== column ? 'none' : this.descending() ? 'descending' : 'ascending';
    }

    changePageSize(size: number): void {
        this.size.set(Number(size));
        this.goToPage(0);
    }

    showDetails(event: EventRow): void {
        this.router.navigate([], {relativeTo: this.route, queryParams: {[EVENT_ID_PARAMETER]: event.eventId}});
    }

    closeDetails(): void {
        this.router.navigate([], {relativeTo: this.route, queryParams: {}});
    }

    private load(): void {
        if (!this.periodIsValid()) {
            return;
        }
        this.api.services().subscribe({
            next: services => this.services.set(services),
            error: () => this.services.set([]),
        });
        this.loading.set(true);
        this.api.events({
            lanId: this.lanId(),
            prompt: this.prompt(),
            from: this.from(),
            to: this.to(),
            failedOnly: this.failedOnly(),
            page: this.page(),
            size: this.size(),
            sort: this.sort(),
            descending: this.descending(),
        }).subscribe({
            next: result => {
                this.events.set(result.content);
                this.totalEvents.set(result.totalElements);
                this.loading.set(false);
            },
            error: failure => {
                this.loading.set(false);
                this.notifications.notifyError('Event log', apiErrorDetail(failure, 'The events could not be loaded.'));
            },
        });
    }
}
