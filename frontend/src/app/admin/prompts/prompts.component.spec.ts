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

    const state = {
        enabled: true, promptVersions: 1, prompts: 0, lastPrompt: null, deletable: false, createdBy: 'SYSTEM',
        createdTimestamp: '2026-10-01T09:00:00', updatedBy: null, updatedTimestamp: null,
    };
    const domains: DomainInfo[] = [
        {id: 2, name: 'Foreign Exchange', activeVersion: 2, backend: 'KDB', ...state},
        {id: 3, name: 'Fund Accounting', activeVersion: null, backend: null, ...state, enabled: false},
    ];
    const version = (overrides: Partial<PromptVersion>): PromptVersion => ({
        id: 10, domainId: 2, version: 1, prompt: 'First prompt', active: false, used: false, createdBy: 'A100001',
        createdTimestamp: '2026-12-01T10:00:00', updatedBy: null, updatedTimestamp: '2026-12-01T10:00:00', ...overrides,
    });
    const fxVersions = [
        version({id: 11, version: 2, prompt: 'Active prompt', active: true, used: true, updatedBy: 'A100002', updatedTimestamp: '2026-12-03T09:30:00'}),
        version({}),
    ];
    const refusedWith = (status: number, detail: string) =>
        throwError(() => new HttpErrorResponse({status, error: {detail}}));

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
        expect(page.querySelectorAll('.prompts__domain')[1].textContent).toContain('No service registered');
        expect(Array.from(page.querySelectorAll('.prompts__domain')).map(domain => domain.textContent?.includes('Disabled')))
            .toEqual([false, true]);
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

        expect(component.editor()).toEqual({prompt: '', activate: true});
    });

    it('edits the text of a version that no request has used', () => {
        component.startEditing(fxVersions[1]);
        fixture.detectChanges();

        expect(page.querySelector('.modal-title')?.textContent).toBe('Edit prompt version 1');
        expect(page.querySelector('.prompts__editor-note')).toBeNull();

        component.updateEditor({prompt: 'Corrected prompt'});
        buttonNamed('Save changes').click();

        expect(api.editPrompt).toHaveBeenCalledWith(10, {prompt: 'Corrected prompt', activate: false});
        expect(api.addPrompt).not.toHaveBeenCalled();
    });

    it('states in the editor of an unused active version that the change takes effect at once', () => {
        api.promptVersions.and.returnValue(of([version({id: 11, version: 2, active: true}), version({})]));
        component.selectDomain(domains[0]);
        component.startEditing(component.versions()[0]);
        fixture.detectChanges();

        expect(page.querySelector('.modal-title')?.textContent).toBe('Edit prompt version 2');
        expect(page.querySelector('.prompts__editor-footer')?.textContent).toContain('The change takes effect for the next request.');
        expect(page.querySelector('.prompts__editor-footer input')).toBeNull();
    });

    it('marks the versions that requests have used and does not offer to delete them', () => {
        const rows = page.querySelectorAll('tbody tr');

        expect(rows[0].querySelector('.prompts__used')?.textContent).toBe('Used by requests');
        expect(rows[1].querySelector('.prompts__used')).toBeNull();
        expect(component.deletionRefusal(fxVersions[0])).toBe('A version that has been used by requests cannot be deleted.');
        expect(component.deletionRefusal(version({active: true})))
            .toBe('The active version cannot be deleted. Activate another version first.');
        expect(component.deletionRefusal(fxVersions[1])).toBeUndefined();
    });

    it('saves the changes to a used version as a new version and proposes to make it the active one', () => {
        component.startEditing(fxVersions[0]);
        fixture.detectChanges();

        expect(page.querySelector('.modal-title')?.textContent).toBe('New prompt version based on version 2');
        expect(page.querySelector('.prompts__editor-note')?.textContent)
            .toBe('Version 2 has been used by requests and keeps its text. Your changes are saved as a new version.');
        expect(page.querySelector('.prompts__editor-footer input')).not.toBeNull();
        expect(component.editor()?.activate).toBeTrue();

        component.updateEditor({prompt: 'Corrected prompt'});
        buttonNamed('Save as new version').click();

        expect(api.addPrompt).toHaveBeenCalledWith(2, {prompt: 'Corrected prompt', activate: true});
        expect(api.editPrompt).not.toHaveBeenCalled();
        expect(component.editor()).toBeUndefined();
    });

    it('does not propose to activate the new version when the used version is not the active one', () => {
        api.promptVersions.and.returnValue(of([fxVersions[0], version({used: true})]));
        component.selectDomain(domains[0]);
        component.startEditing(component.versions()[1]);
        component.save();

        expect(api.addPrompt).toHaveBeenCalledWith(2, {prompt: 'First prompt', activate: false});
    });

    it('switches to saving a new version when the version was used while it was being edited', () => {
        component.startEditing(fxVersions[1]);
        component.updateEditor({prompt: 'Corrected prompt'});
        api.editPrompt.and.returnValue(refusedWith(409, 'Prompt version 1 has been used by requests and cannot be changed.'));
        api.promptVersions.and.returnValue(of([fxVersions[0], version({used: true})]));

        component.save();
        fixture.detectChanges();

        expect(notifications.notifyError)
            .toHaveBeenCalledWith('Prompt versions', 'Prompt version 1 has been used by requests and cannot be changed.');
        expect(component.editor()?.prompt).toBe('Corrected prompt');
        expect(page.querySelector('.modal-title')?.textContent).toBe('New prompt version based on version 1');

        buttonNamed('Save as new version').click();

        expect(api.addPrompt).toHaveBeenCalledWith(2, {prompt: 'Corrected prompt', activate: false});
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

    it('explains a version without stored text and starts its editing with an empty text', () => {
        api.promptVersions.and.returnValue(of([version({id: 12, version: 3, prompt: null, active: true}), version({})]));
        component.selectDomain(domains[0]);
        fixture.detectChanges();
        const rows = page.querySelectorAll('tbody tr');

        expect(rows[0].querySelector('.prompts__built-in')?.textContent)
            .toBe('No text is stored for this version. The prompt built into the application applies.');
        expect(rows[0].querySelector('.prompts__expand')).toBeNull();
        expect(rows[1].querySelector('.prompts__built-in')).toBeNull();
        expect(rows[1].querySelector('.prompts__prompt')?.textContent).toBe('First prompt');

        component.startEditing(component.versions()[0]);
        fixture.detectChanges();

        expect(component.editor()).toEqual({versionId: 12, prompt: '', activate: false});
        expect(page.querySelector('.prompts__editor-footer')?.textContent).toContain('0 characters');

        component.editor.set(undefined);
        component.startNewVersion();

        expect(component.editor()).toEqual({prompt: '', activate: false});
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

    it('reports the reason given by the backend when a change is refused and reads the versions again', () => {
        api.deletePrompt.and.returnValue(refusedWith(409, 'Prompt version 1 has been used by requests and cannot be deleted.'));
        component.deletionCandidateId.set(10);

        component.remove(fxVersions[1]);

        expect(notifications.notifyError)
            .toHaveBeenCalledWith('Prompt versions', 'Prompt version 1 has been used by requests and cannot be deleted.');
        expect(component.busy()).toBeFalse();
        expect(component.deletionCandidateId()).toBeUndefined();
        expect(api.domains).toHaveBeenCalledTimes(2);
    });

    it('keeps the list as it is when a change fails for another reason', () => {
        api.activatePrompt.and.returnValue(refusedWith(500, 'The database is not available.'));

        component.activate(fxVersions[1]);

        expect(notifications.notifyError).toHaveBeenCalledWith('Prompt versions', 'The database is not available.');
        expect(api.domains).toHaveBeenCalledTimes(1);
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
