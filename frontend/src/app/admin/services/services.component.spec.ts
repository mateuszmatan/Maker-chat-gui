import {HttpErrorResponse} from '@angular/common/http';
import {NO_ERRORS_SCHEMA} from '@angular/core';
import {ComponentFixture, discardPeriodicTasks, fakeAsync, TestBed, tick} from '@angular/core/testing';
import {of, Subject, throwError} from 'rxjs';
import {ServiceStatus} from '../../model/admin-model';
import {BbhDatePipe} from '../../pipes/bbh-date-pipe';
import {DurationPipe} from '../../pipes/duration-pipe';
import {AdminApiService} from '../../services/admin-api.service';
import {REFRESH_INTERVAL_MS, ServicesComponent} from './services.component';

describe('ServicesComponent', () => {
    let fixture: ComponentFixture<ServicesComponent>;
    let component: ServicesComponent;
    let page: HTMLElement;
    let api: jasmine.SpyObj<AdminApiService>;

    const service = (overrides: Partial<ServiceStatus>): ServiceStatus => ({
        key: 'backend:kdb', name: 'KDB service', address: 'http://kdb.example/actuator/health', up: true,
        checkedAt: '2026-12-15T10:02:11', lastResponse: '2026-12-15T10:02:11', responseMs: 23, detail: 'HTTP 200', ...overrides,
    });
    const allResponding = [
        service({}),
        service({key: 'database', name: 'Audit database', address: null, responseMs: 4, detail: 'Oracle 19.0'}),
    ];
    const idfNotResponding = [
        ...allResponding,
        service({key: 'idf', name: 'IDF service', address: 'http://idf.example/actuator/health', up: false,
            lastResponse: '2026-12-15T09:40:00', responseMs: null, detail: 'No answer within 5 seconds'}),
        service({key: 'dlp-dictionary', name: 'DLP dictionary', address: null, up: false, lastResponse: null, responseMs: null,
            detail: 'Not loaded from the IDF service yet'}),
    ];

    const open = (statuses: ServiceStatus[] = allResponding): void => {
        api.services.and.returnValue(of(statuses));
        fixture = TestBed.createComponent(ServicesComponent);
        component = fixture.componentInstance;
        fixture.detectChanges();
        page = fixture.nativeElement;
    };
    const rows = (): HTMLTableRowElement[] => Array.from(page.querySelectorAll('tbody tr'));
    const cells = (row: HTMLTableRowElement): string[] => Array.from(row.querySelectorAll('td'))
        .map(cell => (cell.querySelector('.services__name') ?? cell).textContent?.replace(/\s+/g, ' ').trim() ?? '');

    beforeEach(() => {
        api = jasmine.createSpyObj<AdminApiService>('AdminApiService', ['services']);
        TestBed.configureTestingModule({providers: [{provide: AdminApiService, useValue: api}]})
            .overrideComponent(ServicesComponent, {set: {imports: [BbhDatePipe, DurationPipe], schemas: [NO_ERRORS_SCHEMA]}});
    });

    it('lists every service with a green mark, the last response and the response time', () => {
        open();

        expect(rows().length).toBe(2);
        expect(cells(rows()[0])).toEqual(['Up and running', 'KDB service', '12/15/2026 10:02:11', '23 ms', 'HTTP 200']);
        expect(rows()[0].querySelector('.services__address')?.textContent).toBe('http://kdb.example/actuator/health');
        expect(cells(rows()[1])).toEqual(['Up and running', 'Audit database', '12/15/2026 10:02:11', '4 ms', 'Oracle 19.0']);
        expect(rows()[1].querySelector('.services__address')).toBeNull();
        expect(page.querySelectorAll('.services__state--up .services__dot').length).toBe(2);
        expect(page.querySelector('.services__state--down')).toBeNull();
        expect(page.querySelector('.services__summary')?.textContent).toBe('All 2 services are up and running.');
        expect(page.querySelector('.services__summary--down')).toBeNull();
        expect(page.querySelector('.services__refresh .app-hint')?.textContent).toBe('Checked 12/15/2026 10:02:11');
    });

    it('marks a service that is not responding in red and keeps its last response', () => {
        open(idfNotResponding);

        expect(cells(rows()[2])).toEqual(['Not responding', 'IDF service', '12/15/2026 09:40:00', '–', 'No answer within 5 seconds']);
        expect(cells(rows()[3])).toEqual(['Not responding', 'DLP dictionary', 'None since the application started', '–',
            'Not loaded from the IDF service yet']);
        expect(rows()[2].classList).toContain('services__row--down');
        expect(rows()[2].querySelector('.services__state--down .services__dot')).not.toBeNull();
        expect(rows()[0].classList).not.toContain('services__row--down');
        expect(page.querySelector('.services__summary--down')?.textContent).toBe('2 of 4 services are not responding.');
    });

    it('counts a single service that is not responding', () => {
        open(idfNotResponding.slice(0, 3));

        expect(component.summary()).toBe('1 of 3 services is not responding.');
    });

    it('reads the status again on request', () => {
        open();
        api.services.and.returnValue(of(idfNotResponding));

        page.querySelector<HTMLButtonElement>('.services__refresh .btn')?.click();
        fixture.detectChanges();

        expect(api.services).toHaveBeenCalledTimes(2);
        expect(rows().length).toBe(4);
    });

    it('reads the status again every thirty seconds until the section is closed', fakeAsync(() => {
        open();
        expect(api.services).toHaveBeenCalledTimes(1);

        tick(REFRESH_INTERVAL_MS);
        expect(api.services).toHaveBeenCalledTimes(2);

        tick(REFRESH_INTERVAL_MS);
        expect(api.services).toHaveBeenCalledTimes(3);

        fixture.destroy();
        tick(REFRESH_INTERVAL_MS);
        expect(api.services).toHaveBeenCalledTimes(3);
        discardPeriodicTasks();
    }));

    it('shows that the check is running and disables the refresh until the answer arrives', () => {
        const answer = new Subject<ServiceStatus[]>();
        api.services.and.returnValue(answer);
        fixture = TestBed.createComponent(ServicesComponent);
        fixture.detectChanges();
        page = fixture.nativeElement;

        expect(page.querySelector('v6-loader')).not.toBeNull();
        expect(page.querySelector('tbody')?.textContent).toContain('Checking the services…');
        expect(page.querySelector<HTMLButtonElement>('.services__refresh .btn')?.disabled).toBeTrue();
        expect(page.querySelector('.services__summary')).toBeNull();

        answer.next(allResponding);
        fixture.detectChanges();

        expect(page.querySelector('v6-loader')).toBeNull();
        expect(page.querySelector<HTMLButtonElement>('.services__refresh .btn')?.disabled).toBeFalse();
        expect(rows().length).toBe(2);
    });

    it('keeps the last list and names the reason when the status cannot be read', () => {
        open();
        api.services.and.returnValue(throwError(() => new HttpErrorResponse({status: 403, error: {detail: 'Admin permission required.'}})));

        component.refresh();
        fixture.detectChanges();

        expect(page.querySelector('.alert')?.textContent).toBe('Admin permission required.');
        expect(rows().length).toBe(2);
        expect(component.loading()).toBeFalse();

        api.services.and.returnValue(of(allResponding));
        component.refresh();
        fixture.detectChanges();

        expect(page.querySelector('.alert')).toBeNull();
    });

    it('explains an empty list when the first read fails', () => {
        api.services.and.returnValue(throwError(() => new Error('offline')));
        fixture = TestBed.createComponent(ServicesComponent);
        fixture.detectChanges();
        page = fixture.nativeElement;

        expect(page.querySelector('.alert')?.textContent).toBe('The status of the services could not be read.');
        expect(page.querySelector('tbody')?.textContent).toContain('No status is available.');
    });
});
