import {NO_ERRORS_SCHEMA} from '@angular/core';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {of, throwError} from 'rxjs';
import {Metrics} from '../../model/admin-model';
import {AdminApiService} from '../../services/admin-api.service';
import {NotificationService} from '../../services/notification-service';
import {daysAgo, formatDay} from '../../shared/format';
import {MetricsComponent} from './metrics.component';

describe('MetricsComponent', () => {
    let fixture: ComponentFixture<MetricsComponent>;
    let component: MetricsComponent;
    let page: HTMLElement;
    let api: jasmine.SpyObj<AdminApiService>;
    let notifications: jasmine.SpyObj<NotificationService>;

    const metrics: Metrics = {
        total: {key: 'total', prompts: 66, failures: 18, failurePct: 27.3, p95Ms: 3662},
        perDay: [
            {key: '2026-12-10', prompts: 5, failures: 1, failurePct: 20, p95Ms: 2000},
            {key: '2026-12-11', prompts: 3, failures: 0, failurePct: 0, p95Ms: 900},
        ],
        perUser: [{key: 'A100001', prompts: 8, failures: 1, failurePct: 12.5, p95Ms: 2000}],
        perDomain: [{key: '2', prompts: 8, failures: 1, failurePct: 12.5, p95Ms: 2000}],
        p95AiMs: 3040,
        p95BackendMs: 959,
        recentFailures: [{
            eventId: 72, lanId: 'A100001', requestTimestamp: '2026-12-11T14:49:50', promptStart: 'Volume by settlement desk',
            domainId: 2, failed: true, durationMs: 46, failure: 'KDB service is not responding (HTTP 503).',
        }],
    };

    beforeEach(() => {
        api = jasmine.createSpyObj<AdminApiService>('AdminApiService', ['metrics', 'domains']);
        notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['notifyError']);
        api.metrics.and.returnValue(of(metrics));
        api.domains.and.returnValue(of([{id: 2, name: 'Foreign Exchange', activeVersion: 2, backend: 'KDB'}]));

        TestBed.configureTestingModule({
            providers: [{provide: AdminApiService, useValue: api}, {provide: NotificationService, useValue: notifications}],
        }).overrideComponent(MetricsComponent, {set: {imports: [], schemas: [NO_ERRORS_SCHEMA]}});
        fixture = TestBed.createComponent(MetricsComponent);
        component = fixture.componentInstance;
        fixture.detectChanges();
        page = fixture.nativeElement;
    });

    it('loads the last thirty days on opening', () => {
        expect(api.metrics).toHaveBeenCalledOnceWith(daysAgo(29), daysAgo(0));
        expect(page.querySelectorAll('app-bucket-table').length).toBe(3);
    });

    it('summarises prompts, failures and p95 times', () => {
        const summary = component.summary();

        expect(summary?.firstRow.map(cell => cell.value)).toEqual(['66', '18', '27.3%', '3.66 s']);
        expect(summary?.secondRow.map(cell => cell.value))
            .toEqual(['3.04 s', '959 ms', '1', '1', `${formatDay(daysAgo(29))} to ${formatDay(daysAgo(0))}`]);
    });

    it('lists the newest day first and names days and domains for the tables', () => {
        expect(component.newestDaysFirst().map(day => day.key)).toEqual(['2026-12-11', '2026-12-10']);
        expect(component.dayNames()).toEqual({'2026-12-10': '12/10/2026', '2026-12-11': '12/11/2026'});
        expect(component.domainNames()).toEqual({'2': 'Foreign Exchange'});
    });

    it('links every recent failure to its event in the GPM view', () => {
        expect(component.recentFailures()).toEqual([{
            header: '12/11/2026 14:49 · A100001',
            content: 'Volume by settlement desk',
            url: '/gpm?eventId=72',
        }]);
    });

    it('applies a period picked in the calendars and ignores values that are not dates', () => {
        const from = new Date(2026, 9, 1);
        component.pick(component.from, from);
        component.pick(component.to, null);
        component.load();

        expect(api.metrics).toHaveBeenCalledWith(from, daysAgo(0));
    });

    it('does not ask for a period that ends before it starts', () => {
        component.pick(component.from, new Date(2027, 0, 1));
        fixture.detectChanges();
        component.load();

        expect(component.periodIsValid()).toBeFalse();
        expect(api.metrics).toHaveBeenCalledTimes(1);
        expect(page.querySelector('.app-filters__error')).not.toBeNull();
    });

    it('reports a problem when the metrics cannot be loaded and still shows domain ids', () => {
        api.metrics.and.returnValue(throwError(() => new Error('offline')));
        api.domains.and.returnValue(throwError(() => new Error('offline')));

        component.ngOnInit();

        expect(notifications.notifyError).toHaveBeenCalledWith('Metrics', 'The metrics could not be loaded.');
        expect(component.loading()).toBeFalse();
        expect(component.domainNames()).toEqual({});
    });
});
