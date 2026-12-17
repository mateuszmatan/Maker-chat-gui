import {HttpErrorResponse} from '@angular/common/http';
import {NO_ERRORS_SCHEMA} from '@angular/core';
import {ComponentFixture, discardPeriodicTasks, fakeAsync, TestBed, tick} from '@angular/core/testing';
import {FormsModule} from '@angular/forms';
import {of, Subject, throwError} from 'rxjs';
import {BackendService, DomainInfo, ServiceStatus} from '../../model/admin-model';
import {BbhDatePipe} from '../../pipes/bbh-date-pipe';
import {DurationPipe} from '../../pipes/duration-pipe';
import {AdminApiService} from '../../services/admin-api.service';
import {NotificationService} from '../../services/notification-service';
import {ModalComponent} from '../../shared/modal/modal.component';
import {DEFAULT_HEALTH_PATH, REFRESH_INTERVAL_MS, ServicesComponent} from './services.component';

describe('ServicesComponent', () => {
    let fixture: ComponentFixture<ServicesComponent>;
    let component: ServicesComponent;
    let page: HTMLElement;
    let api: jasmine.SpyObj<AdminApiService>;
    let notifications: jasmine.SpyObj<NotificationService>;

    const state = {
        enabled: true, promptVersions: 1, prompts: 0, lastPrompt: null, deletable: false, createdBy: 'SYSTEM',
        createdTimestamp: '2026-10-01T09:00:00', updatedBy: null, updatedTimestamp: null,
    };
    const domains: DomainInfo[] = [
        {id: 2, name: 'Foreign Exchange', activeVersion: 1, backend: 'KDB service', ...state},
        {id: 3, name: 'Fund Accounting Central Pricing', activeVersion: null, backend: 'IDF service', ...state},
        {id: 4, name: 'Securities Lending', activeVersion: null, backend: null, ...state, enabled: false},
    ];
    const registered = (overrides: Partial<BackendService>): BackendService => ({
        id: 1, name: 'KDB service', type: 'SQL', domainId: 2, domainName: 'Foreign Exchange', endpointUrl: 'http://kdb.example/api/kdb/query',
        healthUrl: DEFAULT_HEALTH_PATH, port: 8082, endpoint: 'http://kdb.example:8082/api/kdb/query',
        health: 'http://kdb.example:8082/actuator/health', createdBy: 'SYSTEM', createdTimestamp: '2026-12-01T09:00:00', updatedBy: null,
        updatedTimestamp: null, ...overrides,
    });
    const kdb = registered({});
    const standby = registered({
        id: 2, name: 'KDB service standby', endpointUrl: 'http://kdb-standby.example/api/kdb/query', port: 8083,
        endpoint: 'http://kdb-standby.example:8083/api/kdb/query', health: 'http://kdb-standby.example:8083/actuator/health',
    });
    const idf = registered({
        id: 3, name: 'IDF service', type: 'IDF', domainId: 3, domainName: 'Fund Accounting Central Pricing',
        endpointUrl: 'http://idf.example/api/query', port: 8089, endpoint: 'http://idf.example:8089/api/query',
        health: 'http://idf.example:8089/actuator/health',
    });
    const status = (overrides: Partial<ServiceStatus>): ServiceStatus => ({
        key: 'service:1', name: 'KDB service', address: 'http://kdb.example:8082/actuator/health', up: true,
        checkedAt: '2026-12-15T10:02:11', lastResponse: '2026-12-15T10:02:11', responseMs: 23, detail: 'HTTP 200', serviceId: 1, ...overrides,
    });
    const database = status({key: 'database', name: 'Audit database', address: null, responseMs: 4, detail: 'Oracle 19.0', serviceId: null});
    const allResponding = [status({}), database];
    const idfNotResponding = [
        ...allResponding,
        status({key: 'service:3', name: 'IDF service', address: 'http://idf.example:8089/actuator/health', up: false,
            lastResponse: '2026-12-15T09:40:00', responseMs: null, detail: 'No answer within 5 seconds', serviceId: 3}),
        status({key: 'dlp-dictionary', name: 'DLP dictionary', address: null, up: false, lastResponse: null, responseMs: null,
            detail: 'Not loaded yet. IDF service is not responding (Connection refused).', serviceId: null}),
    ];

    const open = (statuses: ServiceStatus[] = allResponding, services: BackendService[] = [kdb]): void => {
        api.services.and.returnValue(of(statuses));
        api.backendServices.and.returnValue(of(services));
        fixture = TestBed.createComponent(ServicesComponent);
        component = fixture.componentInstance;
        fixture.detectChanges();
        page = fixture.nativeElement;
    };
    const text = (element: Element | null | undefined): string => element?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
    const registeredRows = (): HTMLTableRowElement[] => Array.from(page.querySelectorAll('.services__registered tbody tr'));
    const platformRows = (): HTMLTableRowElement[] => Array.from(page.querySelectorAll('.services__platform tbody tr'));
    const cells = (row: HTMLTableRowElement): string[] => Array.from(row.querySelectorAll('td'))
        .map(cell => text(cell.querySelector('.services__name') ?? cell));
    const button = (label: string, within: ParentNode = page): HTMLButtonElement | undefined =>
        Array.from(within.querySelectorAll<HTMLButtonElement>('button')).find(candidate => text(candidate) === label);
    const field = <T extends HTMLElement>(id: string): T => page.querySelector<T>(`#${id}`) as T;
    const type = (id: string, value: string): void => {
        const input = field<HTMLInputElement>(id);
        input.value = value;
        input.dispatchEvent(new Event('input'));
        fixture.detectChanges();
    };
    const choose = (id: string, index: number): void => {
        const select = field<HTMLSelectElement>(id);
        select.selectedIndex = index;
        select.dispatchEvent(new Event('change'));
        fixture.detectChanges();
    };
    const settle = (): void => {
        fixture.detectChanges();
        tick();
        fixture.detectChanges();
    };

    beforeEach(() => {
        api = jasmine.createSpyObj<AdminApiService>('AdminApiService',
            ['services', 'backendServices', 'domains', 'addBackendService', 'editBackendService', 'deleteBackendService']);
        api.domains.and.returnValue(of(domains));
        notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['notifyError']);
        TestBed.configureTestingModule({
            providers: [{provide: AdminApiService, useValue: api}, {provide: NotificationService, useValue: notifications}],
        }).overrideComponent(ServicesComponent, {
            set: {imports: [FormsModule, BbhDatePipe, DurationPipe, ModalComponent], schemas: [NO_ERRORS_SCHEMA]},
        });
    });

    it('lists every registered service with its status, type, domain, addresses, port and last response', () => {
        open(allResponding, [kdb]);

        expect(registeredRows().length).toBe(1);
        expect(cells(registeredRows()[0])).toEqual(['Up and running HTTP 200', 'KDB service',
            'Foreign Exchange The only service of its type in this domain',
            'REST http://kdb.example:8082/api/kdb/queryHealth http://kdb.example:8082/actuator/health', '8082',
            '12/15/2026 10:02:11 23 ms', 'EditRemove']);
        expect(Array.from(registeredRows()[0].querySelectorAll('.app-table__actions button')).map(text)).toEqual(['Edit', 'Remove']);
        expect(Array.from(registeredRows()[0].querySelectorAll('.services__addresses div')).map(text))
            .toEqual(['REST http://kdb.example:8082/api/kdb/query', 'Health http://kdb.example:8082/actuator/health']);
        expect(text(registeredRows()[0].querySelector('.services__type'))).toBe('SQL data service');
        expect(registeredRows()[0].querySelector('.services__state--up .services__dot')).not.toBeNull();
        expect(page.querySelector('.services__summary')?.textContent).toBe('All 2 services are up and running.');
        expect(page.querySelector('.services__refresh .app-hint')?.textContent).toBe('Checked 12/15/2026 10:02:11');
    });

    it('lists AI Lab, the audit database and the DLP dictionary apart from the registered services', () => {
        open(idfNotResponding, [kdb, idf]);

        expect(platformRows().map(cells)).toEqual([
            ['Up and running', 'Audit database', '12/15/2026 10:02:11', '4 ms', 'Oracle 19.0'],
            ['Not responding', 'DLP dictionary', 'None since the application started', '–',
                'Not loaded yet. IDF service is not responding (Connection refused).'],
        ]);
        expect(platformRows()[1].classList).toContain('services__row--down');
        expect(platformRows()[0].querySelector('.services__address')).toBeNull();
    });

    it('marks a registered service that is not responding in red and keeps its last response', () => {
        open(idfNotResponding, [kdb, idf]);

        const idfRow = registeredRows()[1];
        expect(cells(idfRow)[0]).toBe('Not responding No answer within 5 seconds');
        expect(cells(idfRow)[5]).toBe('12/15/2026 09:40:00 –');
        expect(text(idfRow.querySelector('.services__type'))).toBe('IDF service');
        expect(idfRow.classList).toContain('services__row--down');
        expect(registeredRows()[0].classList).not.toContain('services__row--down');
        expect(page.querySelector('.services__summary--down')?.textContent).toBe('2 of 4 services are not responding.');
    });

    it('counts a single service that is not responding', () => {
        open(idfNotResponding.slice(0, 3), [kdb, idf]);

        expect(component.summary()).toBe('1 of 3 services is not responding.');
    });

    it('names the order in which the services of a domain are asked', () => {
        open(allResponding, [kdb, standby, idf]);

        expect(registeredRows().map(row => text(row.querySelector('.services__order'))))
            .toEqual(['Asked first of 2', 'Asked second of 2', 'The only service of its type in this domain']);
    });

    it('shows a service that has not been checked yet in grey', () => {
        open(allResponding, [kdb, standby]);

        expect(cells(registeredRows()[1])[0]).toBe('Not checked yet');
        expect(registeredRows()[1].querySelector('.services__state--unknown')).not.toBeNull();
        expect(cells(registeredRows()[1])[5]).toBe('None since the application started');
    });

    it('invites the administrator to add a service when none is registered', () => {
        open([database], []);

        expect(text(page.querySelector('.services__registered tbody')))
            .toBe('No backend service is registered. Add one so that the chat can answer the questions of a domain.');
    });

    it('adds a service with the name, type, domain, REST endpoint, health endpoint and port', fakeAsync(() => {
        open();
        const added = new Subject<BackendService>();
        api.addBackendService.and.returnValue(added);

        button('Add service')?.click();
        settle();

        expect(text(page.querySelector('.modal-title'))).toBe('Add service');
        expect(field<HTMLSelectElement>('service-type').selectedIndex).toBe(0);
        expect(field<HTMLSelectElement>('service-domain').selectedIndex).toBe(0);
        expect(Array.from(field<HTMLSelectElement>('service-domain').options).map(text))
            .toEqual(['Foreign Exchange', 'Fund Accounting Central Pricing', 'Securities Lending (disabled)']);
        expect(field<HTMLInputElement>('service-health').value).toBe(DEFAULT_HEALTH_PATH);
        expect(button('Add service', page.querySelector('.modal-footer') as ParentNode)?.disabled).toBeTrue();

        type('service-name', ' Oracle data service ');
        choose('service-domain', 1);
        type('service-endpoint', 'https://oracle.example/api/oracle/query');
        type('service-port', '8084');
        settle();
        const save = button('Add service', page.querySelector('.modal-footer') as ParentNode);
        expect(save?.disabled).toBeFalse();

        save?.click();
        fixture.detectChanges();

        expect(api.addBackendService).toHaveBeenCalledOnceWith({
            name: 'Oracle data service', type: 'SQL', domainId: 3, endpointUrl: 'https://oracle.example/api/oracle/query',
            healthUrl: DEFAULT_HEALTH_PATH, port: 8084,
        });
        expect(save?.disabled).toBeTrue();

        added.next(registered({id: 4, name: 'Oracle data service'}));
        added.complete();
        fixture.detectChanges();

        expect(page.querySelector('app-modal')).toBeNull();
        expect(api.backendServices).toHaveBeenCalledTimes(2);
        discardPeriodicTasks();
    }));

    it('explains the type that is chosen', fakeAsync(() => {
        open();
        button('Add service')?.click();
        settle();

        expect(text(page.querySelector('#service-type + .app-hint'))).toContain('like the KDB service');

        choose('service-type', 1);

        expect(component.form()?.type).toBe('IDF');
        expect(text(page.querySelector('#service-type + .app-hint'))).toContain('DLP dictionary');
        discardPeriodicTasks();
    }));

    it('keeps the form open with the reason when the service is refused', fakeAsync(() => {
        open();
        api.addBackendService.and.returnValue(throwError(() => new HttpErrorResponse({
            status: 409, error: {detail: 'A service named KDB service is already registered.'},
        })));
        component.startAdding();
        component.updateForm({name: 'KDB service', endpointUrl: 'http://kdb.example/api', port: 8082});
        settle();

        component.save();
        fixture.detectChanges();

        expect(text(page.querySelector('.services__form-failure'))).toBe('A service named KDB service is already registered.');
        expect(page.querySelector('app-modal')).not.toBeNull();
        expect(component.busy()).toBeFalse();
        discardPeriodicTasks();
    }));

    it('accepts only whole ports from 1 to 65535 and refuses to save an incomplete form', () => {
        open();
        component.startAdding();
        component.updateForm({name: 'Oracle data service', endpointUrl: 'http://oracle.example/api'});

        for (const port of [null, 0, 65_536, 80.5]) {
            component.updateForm({port});
            expect(component.formComplete()).withContext(String(port)).toBeFalse();
        }
        component.updateForm({port: 65_535});
        expect(component.formComplete()).toBeTrue();

        component.updateForm({name: '  '});
        component.save();
        expect(api.addBackendService).not.toHaveBeenCalled();
    });

    it('changes a service with the values it is registered with', fakeAsync(() => {
        open(allResponding, [kdb, standby]);
        api.editBackendService.and.returnValue(of(standby));

        button('Edit', registeredRows()[1])?.click();
        settle();

        expect(text(page.querySelector('.modal-title'))).toBe('Edit KDB service standby');
        expect(field<HTMLInputElement>('service-endpoint').value).toBe('http://kdb-standby.example/api/kdb/query');
        expect(field<HTMLInputElement>('service-port').value).toBe('8083');

        type('service-port', '8085');
        settle();
        button('Save changes')?.click();
        fixture.detectChanges();

        expect(api.editBackendService).toHaveBeenCalledOnceWith(2, {
            name: 'KDB service standby', type: 'SQL', domainId: 2, endpointUrl: 'http://kdb-standby.example/api/kdb/query',
            healthUrl: DEFAULT_HEALTH_PATH, port: 8085,
        });
        expect(page.querySelector('app-modal')).toBeNull();
        discardPeriodicTasks();
    }));

    it('removes a service after a confirmation and can be cancelled', () => {
        open(allResponding, [kdb, standby]);
        api.deleteBackendService.and.returnValue(of(undefined));

        button('Remove', registeredRows()[1])?.click();
        fixture.detectChanges();

        expect(text(registeredRows()[1].querySelector('.services__confirm'))).toBe('Remove KDB service standby?');
        button('Cancel', registeredRows()[1])?.click();
        fixture.detectChanges();
        expect(registeredRows()[1].querySelector('.services__confirm')).toBeNull();

        button('Remove', registeredRows()[1])?.click();
        fixture.detectChanges();
        button('Remove', registeredRows()[1])?.click();
        fixture.detectChanges();

        expect(api.deleteBackendService).toHaveBeenCalledOnceWith(2);
        expect(component.removalCandidateId()).toBeUndefined();
        expect(api.backendServices).toHaveBeenCalledTimes(2);
    });

    it('reports a removal that fails and reads the list again', () => {
        open(allResponding, [kdb]);
        api.deleteBackendService.and.returnValue(throwError(() => new HttpErrorResponse({status: 404, error: {detail: 'Service 1 not found'}})));

        component.remove(kdb);

        expect(notifications.notifyError).toHaveBeenCalledOnceWith('Services', 'Service 1 not found');
        expect(api.backendServices).toHaveBeenCalledTimes(2);
    });

    it('reports domains that cannot be loaded', () => {
        api.domains.and.returnValue(throwError(() => new Error('offline')));
        open();

        expect(notifications.notifyError).toHaveBeenCalledOnceWith('Services', 'The domains could not be loaded.');
    });

    it('reads the status again on request', () => {
        open();
        api.services.and.returnValue(of(idfNotResponding));
        api.backendServices.and.returnValue(of([kdb, idf]));

        button('Refresh')?.click();
        fixture.detectChanges();

        expect(api.services).toHaveBeenCalledTimes(2);
        expect(registeredRows().length).toBe(2);
        expect(platformRows().length).toBe(2);
    });

    it('reads the status again every thirty seconds until the section is closed', fakeAsync(() => {
        open();
        expect(api.services).toHaveBeenCalledTimes(1);

        tick(REFRESH_INTERVAL_MS);
        expect(api.services).toHaveBeenCalledTimes(2);
        expect(api.backendServices).toHaveBeenCalledTimes(2);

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
        api.backendServices.and.returnValue(of([kdb]));
        fixture = TestBed.createComponent(ServicesComponent);
        fixture.detectChanges();
        page = fixture.nativeElement;

        expect(page.querySelector('v6-loader')).not.toBeNull();
        expect(text(page.querySelector('.services__platform tbody'))).toBe('Checking the services…');
        expect(text(page.querySelector('.services__registered tbody'))).toBe('Reading the registered services…');
        expect(button('Refresh')?.disabled).toBeTrue();
        expect(page.querySelector('.services__summary')).toBeNull();

        answer.next(allResponding);
        answer.complete();
        fixture.detectChanges();

        expect(page.querySelector('v6-loader')).toBeNull();
        expect(button('Refresh')?.disabled).toBeFalse();
        expect(registeredRows().length).toBe(1);
    });

    it('keeps the last list and names the reason when the status cannot be read', () => {
        open();
        api.services.and.returnValue(throwError(() => new HttpErrorResponse({status: 403, error: {detail: 'Admin permission required.'}})));

        component.refresh();
        fixture.detectChanges();

        expect(page.querySelector('.alert')?.textContent).toBe('Admin permission required.');
        expect(registeredRows().length).toBe(1);
        expect(component.loading()).toBeFalse();

        api.services.and.returnValue(of(allResponding));
        component.refresh();
        fixture.detectChanges();

        expect(page.querySelector('.alert')).toBeNull();
    });

    it('explains an empty list when the first read fails', () => {
        api.services.and.returnValue(throwError(() => new Error('offline')));
        api.backendServices.and.returnValue(of([]));
        fixture = TestBed.createComponent(ServicesComponent);
        fixture.detectChanges();
        page = fixture.nativeElement;

        expect(page.querySelector('.alert')?.textContent).toBe('The status of the services could not be read.');
        expect(text(page.querySelector('.services__platform tbody'))).toBe('No status is available.');
    });

    it('names a service of a domain that is no longer registered by the number of the domain', () => {
        open(allResponding, [registered({domainId: 9, domainName: null})]);

        expect(cells(registeredRows()[0])[2]).toBe('Domain 9 The only service of its type in this domain');
        expect(component.typeLabel('IDF')).toBe('IDF service');
    });
});
