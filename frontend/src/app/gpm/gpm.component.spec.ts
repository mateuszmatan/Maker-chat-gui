import {NO_ERRORS_SCHEMA} from '@angular/core';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {FormsModule} from '@angular/forms';
import {ActivatedRoute, convertToParamMap, ParamMap, Router} from '@angular/router';
import {BehaviorSubject, of, throwError} from 'rxjs';
import {EventPage, EventRow} from '../model/admin-model';
import {UserInfo} from '../model/chat-history-model';
import {BbhDatePipe} from '../pipes/bbh-date-pipe';
import {DurationPipe} from '../pipes/duration-pipe';
import {GpmApiService} from '../services/gpm-api.service';
import {NotificationService} from '../services/notification-service';
import {UserService} from '../services/user-service';
import {daysAgo} from '../shared/format';
import {GpmComponent} from './gpm.component';

describe('GpmComponent', () => {
    let fixture: ComponentFixture<GpmComponent>;
    let component: GpmComponent;
    let page: HTMLElement;
    let api: jasmine.SpyObj<GpmApiService>;
    let notifications: jasmine.SpyObj<NotificationService>;
    let router: jasmine.SpyObj<Router>;
    let queryParameters: BehaviorSubject<ParamMap>;

    const event = (overrides: Partial<EventRow>): EventRow => ({
        eventId: 71, lanId: 'A100001', requestTimestamp: '2026-12-11T14:49:50', promptStart: 'Show me the total FX volume by',
        domainId: 2, failed: false, durationMs: 777, ...overrides,
    });
    const firstPage: EventPage = {
        content: [event({}), event({eventId: 72, lanId: null, domainId: 9, failed: true, durationMs: 46})],
        totalElements: 66,
    };
    const lastQuery = () => api.events.calls.mostRecent().args[0];

    beforeEach(() => {
        api = jasmine.createSpyObj<GpmApiService>('GpmApiService', ['events', 'details']);
        notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['notifyError']);
        router = jasmine.createSpyObj<Router>('Router', ['navigate']);
        queryParameters = new BehaviorSubject(convertToParamMap({}));
        api.events.and.returnValue(of(firstPage));
        const userData$ = new BehaviorSubject<UserInfo>({name: 'ANN', domains: [{id: 2, name: 'Foreign Exchange'}]});

        TestBed.configureTestingModule({
            providers: [
                {provide: GpmApiService, useValue: api},
                {provide: NotificationService, useValue: notifications},
                {provide: Router, useValue: router},
                {provide: ActivatedRoute, useValue: {queryParamMap: queryParameters}},
                {provide: UserService, useValue: {userData$}},
            ],
        }).overrideComponent(GpmComponent, {
            set: {imports: [FormsModule, BbhDatePipe, DurationPipe], schemas: [NO_ERRORS_SCHEMA]},
        });
        fixture = TestBed.createComponent(GpmComponent);
        component = fixture.componentInstance;
        fixture.detectChanges();
        page = fixture.nativeElement;
    });

    it('loads the newest events of the last thirty days on opening', () => {
        expect(api.events).toHaveBeenCalledOnceWith({
            lanId: '', prompt: '', from: daysAgo(29), to: daysAgo(0), failedOnly: false,
            page: 0, size: 25, sort: 'requestTimestamp', descending: true,
        });
    });

    it('shows LAN ID, time, prompt start, domain, result and duration of every event', () => {
        const rows = page.querySelectorAll('tbody tr');

        expect(rows.length).toBe(2);
        expect(rows[0].textContent).toContain('12/11/2026 14:49:50');
        expect(rows[0].textContent).toContain('A100001');
        expect(rows[0].textContent).toContain('Show me the total FX volume by');
        expect(rows[0].textContent).toContain('Foreign Exchange');
        expect(rows[0].textContent).toContain('Success');
        expect(rows[0].textContent).toContain('777 ms');
        expect(rows[1].textContent).toContain('Failed');
        expect(rows[1].textContent).toContain('Domain 9');
        expect(page.querySelector('.gpm__paging-summary')?.textContent).toBe('Events 1 to 25 of 66');
    });

    it('names a missing domain with a dash', () => {
        expect(component.domainName(null)).toBe('–');
    });

    it('searches with the entered filters from the first page', () => {
        component.goToPage(2);
        component.lanId.set('a100');
        component.prompt.set('volume');
        component.failedOnly.set(true);
        page.querySelector('form')?.dispatchEvent(new Event('submit'));

        expect(lastQuery()).toEqual(jasmine.objectContaining({lanId: 'a100', prompt: 'volume', failedOnly: true, page: 0}));
    });

    it('resets the filters to the default period', () => {
        component.lanId.set('a100');
        component.failedOnly.set(true);
        component.pick(component.from, new Date(2026, 0, 1));
        component.reset();

        expect(lastQuery()).toEqual(jasmine.objectContaining({lanId: '', failedOnly: false, from: daysAgo(29), to: daysAgo(0)}));
    });

    it('sorts by a clicked column and reverses the order on the second click', () => {
        const lanIdHeader = page.querySelectorAll<HTMLElement>('th.app-table__sortable')[1];

        lanIdHeader.click();
        expect(lastQuery()).toEqual(jasmine.objectContaining({sort: 'lanId', descending: false, page: 0}));
        expect(component.ariaSort('lanId')).toBe('ascending');

        lanIdHeader.click();
        expect(lastQuery()).toEqual(jasmine.objectContaining({sort: 'lanId', descending: true}));
        expect(component.ariaSort('lanId')).toBe('descending');
        expect(component.ariaSort('promptStart')).toBe('none');
    });

    it('sorts durations with the slowest request first', () => {
        component.sortBy('durationMs');

        expect(lastQuery()).toEqual(jasmine.objectContaining({sort: 'durationMs', descending: true}));
    });

    it('moves between pages and changes the page size', () => {
        component.goToPage(1);
        expect(lastQuery()).toEqual(jasmine.objectContaining({page: 1, size: 25}));
        expect(component.firstRow()).toBe(26);
        expect(component.lastRow()).toBe(50);
        expect(component.isLastPage()).toBeFalse();

        component.changePageSize(100);
        expect(lastQuery()).toEqual(jasmine.objectContaining({page: 0, size: 100}));
        expect(component.lastRow()).toBe(66);
        expect(component.isLastPage()).toBeTrue();
    });

    it('does not search a period that ends before it starts', () => {
        component.pick(component.from, new Date(2027, 0, 1));
        component.pick(component.to, 'not a date');
        component.search();

        expect(api.events).toHaveBeenCalledTimes(1);
    });

    it('puts the event into the address when details are requested and removes it on closing', () => {
        const route = TestBed.inject(ActivatedRoute);

        page.querySelector<HTMLButtonElement>('tbody .btn')?.click();
        expect(router.navigate).toHaveBeenCalledWith([], {relativeTo: route, queryParams: {eventId: 71}});

        component.closeDetails();
        expect(router.navigate).toHaveBeenCalledWith([], {relativeTo: route, queryParams: {}});
    });

    it('opens the details of the event named in the address', () => {
        queryParameters.next(convertToParamMap({eventId: '72'}));
        fixture.detectChanges();
        expect(component.openedEventId()).toBe(72);
        expect(page.querySelector('app-event-details')).not.toBeNull();

        queryParameters.next(convertToParamMap({eventId: 'abc'}));
        fixture.detectChanges();
        expect(component.openedEventId()).toBeUndefined();
        expect(page.querySelector('app-event-details')).toBeNull();
    });

    it('reports a problem when the events cannot be loaded and explains an empty result', () => {
        api.events.and.returnValue(throwError(() => new Error('offline')));
        component.search();
        expect(notifications.notifyError).toHaveBeenCalledWith('Event log', 'The events could not be loaded.');
        expect(component.loading()).toBeFalse();

        api.events.and.returnValue(of({content: [], totalElements: 0}));
        component.search();
        fixture.detectChanges();
        expect(page.querySelector('tbody')?.textContent).toContain('No events match the filters.');
        expect(component.firstRow()).toBe(0);
    });
});
