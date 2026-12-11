import {HttpErrorResponse} from '@angular/common/http';
import {NO_ERRORS_SCHEMA} from '@angular/core';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {FormsModule} from '@angular/forms';
import {of, throwError} from 'rxjs';
import {DomainInfo, PromptVersion} from '../../model/admin-model';
import {BbhDatePipe} from '../../pipes/bbh-date-pipe';
import {AdminApiService} from '../../services/admin-api.service';
import {NotificationService} from '../../services/notification-service';
import {ModalComponent} from '../../shared/modal/modal.component';
import {PromptsComponent} from './prompts.component';

describe('PromptsComponent', () => {
    let fixture: ComponentFixture<PromptsComponent>;
    let component: PromptsComponent;
    let page: HTMLElement;
    let api: jasmine.SpyObj<AdminApiService>;
    let notifications: jasmine.SpyObj<NotificationService>;

    const domains: DomainInfo[] = [
        {id: 2, name: 'Foreign Exchange', activeVersion: 2, backend: 'KDB'},
        {id: 3, name: 'Fund Accounting', activeVersion: null, backend: null},
    ];
    const version = (overrides: Partial<PromptVersion>): PromptVersion => ({
        id: 10, domainId: 2, version: 1, prompt: 'First prompt', active: false, createdBy: 'A100001',
        createdTimestamp: '2026-12-01T10:00:00', updatedBy: null, updatedTimestamp: '2026-12-01T10:00:00', ...overrides,
    });
    const fxVersions = [
        version({id: 11, version: 2, prompt: 'Active prompt', active: true, updatedBy: 'A100002', updatedTimestamp: '2026-12-03T09:30:00'}),
        version({}),
    ];

    const buttonNamed = (name: string): HTMLButtonElement =>
        Array.from(page.querySelectorAll('button')).find(button => button.textContent?.trim() === name) as HTMLButtonElement;

    beforeEach(() => {
        api = jasmine.createSpyObj<AdminApiService>('AdminApiService',
            ['domains', 'promptVersions', 'addPrompt', 'editPrompt', 'activatePrompt', 'deletePrompt']);
        notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['notifyError']);
        api.domains.and.returnValue(of(domains));
        api.promptVersions.and.callFake(domainId => of(domainId === 2 ? fxVersions : []));
        api.addPrompt.and.returnValue(of(fxVersions[0]));
        api.editPrompt.and.returnValue(of(fxVersions[0]));
        api.activatePrompt.and.returnValue(of(fxVersions[1]));
        api.deletePrompt.and.returnValue(of(undefined));

        TestBed.configureTestingModule({
            providers: [{provide: AdminApiService, useValue: api}, {provide: NotificationService, useValue: notifications}],
        }).overrideComponent(PromptsComponent, {
            set: {imports: [FormsModule, BbhDatePipe, ModalComponent], schemas: [NO_ERRORS_SCHEMA]},
        });
        fixture = TestBed.createComponent(PromptsComponent);
        component = fixture.componentInstance;
        fixture.detectChanges();
        page = fixture.nativeElement;
    });

    it('lists the domains with their data service and shows the versions of the first one', () => {
        expect(page.querySelectorAll('.prompts__domain').length).toBe(2);
        expect(page.querySelector('.prompts__domain')?.textContent).toContain('KDB');
        expect(page.querySelectorAll('.prompts__domain')[1].textContent).toContain('No data service');
        expect(page.querySelectorAll('tbody tr').length).toBe(2);
        expect(page.querySelector('tbody tr')?.textContent).toContain('Active');
        expect(api.promptVersions).toHaveBeenCalledWith(2);
    });

    it('loads the versions of another domain when it is selected', () => {
        page.querySelectorAll<HTMLButtonElement>('.prompts__domain')[1].click();
        fixture.detectChanges();

        expect(api.promptVersions).toHaveBeenCalledWith(3);
        expect(page.querySelector('tbody')?.textContent).toContain('This domain has no prompt yet');
    });

    it('starts a new version from the active prompt and saves it as a new version', () => {
        buttonNamed('New version').click();
        fixture.detectChanges();

        expect(component.editor()?.prompt).toBe('Active prompt');
        expect(component.editor()?.activate).toBeFalse();
        expect(page.querySelector('.modal-title')?.textContent).toBe('New prompt version for Foreign Exchange');

        component.updateEditor({prompt: 'Improved prompt', activate: true});
        buttonNamed('Save as new version').click();

        expect(api.addPrompt).toHaveBeenCalledWith(2, {prompt: 'Improved prompt', activate: true});
        expect(component.editor()).toBeUndefined();
        expect(api.domains).toHaveBeenCalledTimes(2);
    });

    it('proposes to activate the first version of a domain without an active prompt', () => {
        component.selectDomain(domains[1]);
        component.startNewVersion();

        expect(component.editor()).toEqual({alreadyActive: false, prompt: '', activate: true});
    });

    it('edits the text of an existing version', () => {
        component.startEditing(fxVersions[1]);
        component.updateEditor({prompt: 'Corrected prompt'});
        component.save();

        expect(component.editorTitle({id: 10, version: 1, alreadyActive: false, prompt: '', activate: false})).toBe('Edit prompt version 1');
        expect(api.editPrompt).toHaveBeenCalledWith(10, {prompt: 'Corrected prompt', activate: false});
    });

    it('does not save an empty prompt', () => {
        component.startNewVersion();
        component.updateEditor({prompt: '   '});
        component.save();

        expect(api.addPrompt).not.toHaveBeenCalled();
        expect(component.editor()).toBeDefined();
    });

    it('sets an inactive version as the active one', () => {
        buttonNamed('Set as active').click();

        expect(api.activatePrompt).toHaveBeenCalledWith(10);
    });

    it('deletes a version only after confirmation', () => {
        const deleteButtons = Array.from(page.querySelectorAll('button')).filter(button => button.textContent?.trim() === 'Delete');
        expect(deleteButtons[0].disabled).toBeTrue();

        deleteButtons[1].click();
        fixture.detectChanges();
        expect(api.deletePrompt).not.toHaveBeenCalled();
        expect(page.querySelector('.prompts__confirm')?.textContent).toBe('Delete version 1?');

        page.querySelector('.prompts__confirm')?.parentElement?.querySelector<HTMLButtonElement>('.btn-primary')?.click();
        expect(api.deletePrompt).toHaveBeenCalledWith(10);
        expect(component.deletionCandidateId()).toBeUndefined();
    });

    it('expands and collapses the full prompt text', () => {
        component.toggleExpanded(fxVersions[1]);
        expect(component.expandedVersionId()).toBe(10);

        component.toggleExpanded(fxVersions[1]);
        expect(component.expandedVersionId()).toBeUndefined();
    });

    it('builds the history from creations and from changes made by a user, newest first', () => {
        expect(component.history().map(entry => entry.description)).toEqual([
            'Version 2 changed by A100002',
            'Version 2 created by A100001',
            'Version 1 created by A100001',
        ]);
        expect(component.history()[0].date).toBe('12/03/2026 09:30');
    });

    it('reports the reason given by the backend when a change is refused', () => {
        api.deletePrompt.and.returnValue(throwError(() =>
            new HttpErrorResponse({status: 409, error: {detail: 'The active prompt cannot be deleted.'}})));

        component.remove(fxVersions[0]);

        expect(notifications.notifyError).toHaveBeenCalledWith('Prompt versions', 'The active prompt cannot be deleted.');
        expect(component.busy()).toBeFalse();
    });

    it('reports a problem when domains or versions cannot be loaded', () => {
        api.promptVersions.and.returnValue(throwError(() => new Error('offline')));
        component.selectDomain(domains[0]);
        api.domains.and.returnValue(throwError(() => new Error('offline')));
        component.ngOnInit();

        expect(notifications.notifyError).toHaveBeenCalledWith('Prompt versions', 'The prompt versions could not be loaded.');
        expect(notifications.notifyError).toHaveBeenCalledWith('Prompt versions', 'The domains could not be loaded.');
    });
});
