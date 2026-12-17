import {HttpErrorResponse} from '@angular/common/http';
import {NO_ERRORS_SCHEMA} from '@angular/core';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {FormsModule} from '@angular/forms';
import {of, Subject, throwError} from 'rxjs';
import {DomainInfo} from '../../model/admin-model';
import {BbhDatePipe} from '../../pipes/bbh-date-pipe';
import {AdminApiService} from '../../services/admin-api.service';
import {NotificationService} from '../../services/notification-service';
import {ModalComponent} from '../../shared/modal/modal.component';
import {DELETION_REFUSAL, DomainsComponent} from './domains.component';

describe('DomainsComponent', () => {
    let fixture: ComponentFixture<DomainsComponent>;
    let component: DomainsComponent;
    let page: HTMLElement;
    let api: jasmine.SpyObj<AdminApiService>;
    let notifications: jasmine.SpyObj<NotificationService>;

    const domain = (overrides: Partial<DomainInfo>): DomainInfo => ({
        id: 2, name: 'Foreign Exchange', activeVersion: 2, backend: 'KDB service, KDB service standby', enabled: true, promptVersions: 2,
        prompts: 31, lastPrompt: '2026-12-16T09:30:00', deletable: false, createdBy: 'SYSTEM', createdTimestamp: '2026-10-01T09:00:00',
        updatedBy: null, updatedTimestamp: null, ...overrides,
    });
    const foreignExchange = domain({});
    const pricing = domain({
        id: 3, name: 'Fund Accounting Central Pricing', activeVersion: 1, backend: 'IDF service', promptVersions: 1, prompts: 1,
        lastPrompt: '2026-12-15T16:05:00',
    });
    const lending = domain({
        id: 4, name: 'Securities Lending', activeVersion: null, backend: null, enabled: false, promptVersions: 0, prompts: 0,
        lastPrompt: null, deletable: true,
    });
    const refusal = (status: number, detail: string): HttpErrorResponse => new HttpErrorResponse({status, error: {detail}});

    const open = (domains: DomainInfo[] = [foreignExchange, pricing, lending]): void => {
        api.domains.and.returnValue(of(domains));
        fixture = TestBed.createComponent(DomainsComponent);
        component = fixture.componentInstance;
        fixture.detectChanges();
        page = fixture.nativeElement;
    };
    const text = (element: Element | null | undefined): string => element?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
    const rows = (): HTMLTableRowElement[] => Array.from(page.querySelectorAll('.domains__list tbody tr'));
    const cells = (row: HTMLTableRowElement): string[] => Array.from(row.querySelectorAll('td')).map(text);
    const actions = (row: HTMLTableRowElement): string[] =>
        Array.from(row.querySelectorAll<HTMLButtonElement>('.app-table__actions button')).map(text);
    const button = (label: string, within: ParentNode = page): HTMLButtonElement =>
        Array.from(within.querySelectorAll<HTMLButtonElement>('button')).find(candidate => text(candidate) === label) as HTMLButtonElement;
    const click = (label: string, within: ParentNode = page): void => {
        button(label, within).click();
        fixture.detectChanges();
    };
    const nameField = (): HTMLInputElement => page.querySelector<HTMLInputElement>('#domain-name') as HTMLInputElement;
    const enabledField = (): HTMLInputElement => page.querySelector<HTMLInputElement>('#domain-enabled') as HTMLInputElement;
    const typeName = (value: string): void => {
        nameField().value = value;
        nameField().dispatchEvent(new Event('input'));
        fixture.detectChanges();
    };
    const settle = async (): Promise<void> => {
        fixture.detectChanges();
        await fixture.whenStable();
        fixture.detectChanges();
    };

    beforeEach(() => {
        api = jasmine.createSpyObj<AdminApiService>('AdminApiService', ['domains', 'addDomain', 'editDomain', 'deleteDomain']);
        notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['notifyError']);
        TestBed.configureTestingModule({
            providers: [{provide: AdminApiService, useValue: api}, {provide: NotificationService, useValue: notifications}],
        }).overrideComponent(DomainsComponent, {
            set: {imports: [FormsModule, BbhDatePipe, ModalComponent], schemas: [NO_ERRORS_SCHEMA]},
        });
    });

    it('lists every domain with its state, active prompt, last prompt and services', () => {
        open();

        expect(rows().map(cells)).toEqual([
            ['Enabled Offered in the chat', 'Foreign ExchangeDomain 2', 'Version 2 2 versions', '12/16/2026 09:30:00 31 prompts in total',
                'KDB service, KDB service standby', 'EditDisableDelete'],
            ['Enabled Offered in the chat', 'Fund Accounting Central PricingDomain 3', 'Version 1 1 version',
                '12/15/2026 16:05:00 1 prompt in total', 'IDF service', 'EditDisableDelete'],
            ['Disabled Hidden from the chat', 'Securities LendingDomain 4', 'No active prompt0 versions', 'No prompt yet',
                'No service registered', 'EditEnableDelete'],
        ]);
        expect(rows().map(row => row.classList.contains('domains__row--disabled'))).toEqual([false, false, true]);
    });

    it('summarises how many domains the chat offers', () => {
        open();
        expect(text(page.querySelector('.domains__summary'))).toBe('2 of 3 domains are offered in the chat. 1 is disabled.');

        open([foreignExchange]);
        expect(text(page.querySelector('.domains__summary'))).toBe('1 of 1 domain is offered in the chat.');
        expect(page.querySelector('.domains__summary--disabled')).toBeNull();

        open([domain({enabled: false}), lending]);
        expect(text(page.querySelector('.domains__summary'))).toBe('0 of 2 domains are offered in the chat. 2 are disabled.');
    });

    it('offers no deletion for a domain that has prompts and offers it for a domain without any', () => {
        open();

        expect(rows().map(row => button('Delete', row).disabled)).toEqual([true, true, false]);
        expect(component.deletionRefusal).toBe(DELETION_REFUSAL);
    });

    it('tells an administrator that no domain is registered yet', () => {
        open([]);

        expect(cells(rows()[0])).toEqual(['No domain is registered. Add one so that the chat can offer it.']);
        expect(page.querySelector('.domains__summary')).toBeNull();
    });

    it('shows that the domains are being read and then the reason when they cannot be read', () => {
        const reading = new Subject<DomainInfo[]>();
        api.domains.and.returnValue(reading);
        fixture = TestBed.createComponent(DomainsComponent);
        fixture.detectChanges();
        page = fixture.nativeElement;

        expect(cells(rows()[0])).toEqual(['Reading the domains…']);
        expect(page.querySelector('v6-loader')).not.toBeNull();
        expect(button('Refresh').disabled).toBeTrue();

        reading.error(refusal(500, 'The audit database is not reachable.'));
        fixture.detectChanges();

        expect(text(page.querySelector('.alert-danger'))).toBe('The audit database is not reachable.');
        expect(button('Refresh').disabled).toBeFalse();
    });

    it('reads the domains again on refresh and clears an earlier failure', () => {
        api.domains.and.returnValue(throwError(() => new Error('offline')));
        fixture = TestBed.createComponent(DomainsComponent);
        fixture.detectChanges();
        page = fixture.nativeElement;
        expect(text(page.querySelector('.alert-danger'))).toBe('The domains could not be read.');

        api.domains.and.returnValue(of([foreignExchange]));
        click('Refresh');

        expect(page.querySelector('.alert-danger')).toBeNull();
        expect(rows().length).toBe(1);
    });

    it('adds an enabled domain with the trimmed name and reads the list again', async () => {
        open();
        api.addDomain.and.returnValue(of(lending));

        click('Add domain');
        await settle();
        expect(text(page.querySelector('.modal-title'))).toBe('Add domain');
        expect(enabledField().checked).toBeTrue();
        expect(button('Add domain', page.querySelector('.modal-footer') as HTMLElement).disabled).toBeTrue();

        typeName('  Transfer Agency ');
        click('Add domain', page.querySelector('.modal-footer') as HTMLElement);

        expect(api.addDomain).toHaveBeenCalledOnceWith({name: 'Transfer Agency', enabled: true});
        expect(page.querySelector('app-modal')).toBeNull();
        expect(api.domains).toHaveBeenCalledTimes(2);
    });

    it('adds a domain as disabled when the administrator clears the check box', async () => {
        open();
        api.addDomain.and.returnValue(of(lending));

        click('Add domain');
        await settle();
        typeName('Transfer Agency');
        enabledField().click();
        fixture.detectChanges();
        click('Add domain', page.querySelector('.modal-footer') as HTMLElement);

        expect(api.addDomain).toHaveBeenCalledOnceWith({name: 'Transfer Agency', enabled: false});
    });

    it('keeps the form open and shows the reason when the name is already taken', async () => {
        open();
        api.addDomain.and.returnValue(throwError(() => refusal(409, 'A domain named Foreign Exchange already exists.')));

        click('Add domain');
        await settle();
        typeName('Foreign Exchange');
        click('Add domain', page.querySelector('.modal-footer') as HTMLElement);

        expect(text(page.querySelector('.domains__form-failure'))).toBe('A domain named Foreign Exchange already exists.');
        expect(page.querySelector('app-modal')).not.toBeNull();
        expect(api.domains).toHaveBeenCalledTimes(1);
    });

    it('renames a domain and keeps its state', async () => {
        open();
        api.editDomain.and.returnValue(of(foreignExchange));

        click('Edit', rows()[0]);
        await settle();
        expect(text(page.querySelector('.modal-title'))).toBe('Edit Foreign Exchange');
        expect(nameField().value).toBe('Foreign Exchange');
        expect(enabledField().checked).toBeTrue();

        typeName('FX Volumes');
        click('Save changes');

        expect(api.editDomain).toHaveBeenCalledOnceWith(2, {name: 'FX Volumes', enabled: true});
        expect(page.querySelector('app-modal')).toBeNull();
    });

    it('closes the form without saving', async () => {
        open();

        click('Edit', rows()[2]);
        await settle();
        expect(enabledField().checked).toBeFalse();
        click('Cancel', page.querySelector('.modal-footer') as HTMLElement);

        expect(page.querySelector('app-modal')).toBeNull();
        expect(api.editDomain).not.toHaveBeenCalled();
    });

    it('asks before a domain is disabled and then hides it from the chat', () => {
        open();
        api.editDomain.and.returnValue(of(domain({enabled: false})));

        click('Disable', rows()[0]);
        expect(text(rows()[0].querySelector('.domains__confirm'))).toBe('Disable Foreign Exchange? The chat stops offering it.');
        expect(actions(rows()[0])).toEqual(['Disable', 'Cancel']);
        expect(api.editDomain).not.toHaveBeenCalled();

        click('Disable', rows()[0]);

        expect(api.editDomain).toHaveBeenCalledOnceWith(2, {name: 'Foreign Exchange', enabled: false});
        expect(api.domains).toHaveBeenCalledTimes(2);
        expect(rows()[0].querySelector('.domains__confirm')).toBeNull();
    });

    it('leaves the domain enabled when the administrator cancels', () => {
        open();

        click('Disable', rows()[1]);
        click('Cancel', rows()[1]);

        expect(actions(rows()[1])).toEqual(['Edit', 'Disable', 'Delete']);
        expect(api.editDomain).not.toHaveBeenCalled();
    });

    it('enables a disabled domain at once', () => {
        open();
        api.editDomain.and.returnValue(of(domain({id: 4, name: 'Securities Lending'})));

        click('Enable', rows()[2]);

        expect(api.editDomain).toHaveBeenCalledOnceWith(4, {name: 'Securities Lending', enabled: true});
        expect(api.domains).toHaveBeenCalledTimes(2);
    });

    it('asks before a domain is deleted and names its services', () => {
        open([foreignExchange, lending, domain({id: 5, name: 'Transfer Agency', backend: 'Agency data service', prompts: 0,
            promptVersions: 0, lastPrompt: null, activeVersion: null, deletable: true})]);
        api.deleteDomain.and.returnValue(of(undefined));

        click('Delete', rows()[2]);
        expect(text(rows()[2].querySelector('.domains__confirm'))).toBe('Delete Transfer Agency and its services?');
        click('Cancel', rows()[2]);

        click('Delete', rows()[1]);
        expect(text(rows()[1].querySelector('.domains__confirm'))).toBe('Delete Securities Lending?');
        click('Delete', rows()[1]);

        expect(api.deleteDomain).toHaveBeenCalledOnceWith(4);
        expect(api.domains).toHaveBeenCalledTimes(2);
    });

    it('reports why a domain could not be deleted and reads the list again', () => {
        open();
        api.deleteDomain.and.returnValue(throwError(() =>
            refusal(409, 'Domain Securities Lending has prompts and cannot be deleted. Disable it instead.')));

        click('Delete', rows()[2]);
        click('Delete', rows()[2]);

        expect(notifications.notifyError).toHaveBeenCalledOnceWith('Domains',
            'Domain Securities Lending has prompts and cannot be deleted. Disable it instead.');
        expect(rows()[2].querySelector('.domains__confirm')).toBeNull();
        expect(api.domains).toHaveBeenCalledTimes(2);
    });

    it('reports a general message when a change fails without a reason', () => {
        open();
        api.editDomain.and.returnValue(throwError(() => new Error('offline')));

        click('Enable', rows()[2]);

        expect(notifications.notifyError).toHaveBeenCalledOnceWith('Domains', 'The domain could not be enabled.');
    });

    it('does not save a form without a name', async () => {
        open();

        click('Add domain');
        await settle();
        typeName('   ');
        component.save();

        expect(api.addDomain).not.toHaveBeenCalled();
    });
});
