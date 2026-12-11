import {HttpErrorResponse} from '@angular/common/http';
import {NO_ERRORS_SCHEMA} from '@angular/core';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {FormsModule} from '@angular/forms';
import {of, throwError} from 'rxjs';
import {AdminUser, RoleMapping} from '../../model/admin-model';
import {AdminApiService} from '../../services/admin-api.service';
import {NotificationService} from '../../services/notification-service';
import {ModalComponent} from '../../shared/modal/modal.component';
import {parsePermissions, UsersComponent} from './users.component';

describe('UsersComponent', () => {
    let fixture: ComponentFixture<UsersComponent>;
    let component: UsersComponent;
    let page: HTMLElement;
    let api: jasmine.SpyObj<AdminApiService>;
    let notifications: jasmine.SpyObj<NotificationService>;

    const ann: AdminUser = {id: 1, lanId: 'A100001', name: 'Ann', permissions: ['read', 'gpm'], disabled: false};
    const bob: AdminUser = {id: 2, lanId: 'A100002', name: null, permissions: [], disabled: true};
    const fxRole: RoleMapping = {id: 4, role: 'AIDEN_FX', configId: 2};

    beforeEach(() => {
        api = jasmine.createSpyObj<AdminApiService>('AdminApiService', ['users', 'saveUser', 'roles', 'saveRole', 'deleteRole']);
        notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['notifyError']);
        api.users.and.returnValue(of([ann, bob]));
        api.roles.and.returnValue(of([fxRole]));
        api.saveUser.and.returnValue(of(ann));
        api.saveRole.and.returnValue(of(fxRole));
        api.deleteRole.and.returnValue(of(undefined));

        TestBed.configureTestingModule({
            providers: [{provide: AdminApiService, useValue: api}, {provide: NotificationService, useValue: notifications}],
        }).overrideComponent(UsersComponent, {set: {imports: [FormsModule, ModalComponent], schemas: [NO_ERRORS_SCHEMA]}});
        fixture = TestBed.createComponent(UsersComponent);
        component = fixture.componentInstance;
        fixture.detectChanges();
        page = fixture.nativeElement;
    });

    it('lists users with permissions and status, and the role mappings', () => {
        const rows = page.querySelectorAll('tbody tr');

        expect(rows.length).toBe(3);
        expect(rows[0].textContent).toContain('A100001');
        expect(rows[0].querySelectorAll('.app-tag').length).toBe(2);
        expect(rows[0].textContent).toContain('Active');
        expect(rows[1].textContent).toContain('Disabled');
        expect(rows[1].textContent).toContain('None');
        expect(rows[2].textContent).toContain('AIDEN_FX');
    });

    it('splits permissions on commas, trims them and drops duplicates', () => {
        expect(parsePermissions(' read, gpm ,,read , admin')).toEqual(['read', 'gpm', 'admin']);
        expect(parsePermissions('')).toEqual([]);
    });

    it('adds a user with the entered permissions', () => {
        component.startAddingUser();
        component.updateUserEditor({lanId: ' A100009 ', name: ' Eve ', permissions: 'read, admin'});
        component.saveUser();

        expect(api.saveUser).toHaveBeenCalledWith(undefined,
            {lanId: 'A100009', name: 'Eve', permissions: ['read', 'admin'], disabled: false});
        expect(component.userEditor()).toBeUndefined();
        expect(api.users).toHaveBeenCalledTimes(2);
    });

    it('edits an existing user and keeps an empty name empty', () => {
        component.startEditingUser(bob);
        expect(component.userEditor()).toEqual({id: 2, lanId: 'A100002', name: '', permissions: '', disabled: true});

        component.updateUserEditor({permissions: 'gpm'});
        component.saveUser();

        expect(api.saveUser).toHaveBeenCalledWith(2, {lanId: 'A100002', name: null, permissions: ['gpm'], disabled: true});
    });

    it('does not save a user without a LAN ID', () => {
        component.startAddingUser();
        component.saveUser();

        expect(api.saveUser).not.toHaveBeenCalled();
    });

    it('disables and enables a user without changing anything else', () => {
        component.setDisabled(ann, true);

        expect(api.saveUser).toHaveBeenCalledWith(1, {lanId: 'A100001', name: 'Ann', permissions: ['read', 'gpm'], disabled: true});
    });

    it('adds and edits a role mapping', () => {
        component.startAddingRole();
        component.updateRoleEditor({role: ' P_FA_CASH_V ', configId: 3});
        component.saveRole();
        component.startEditingRole(fxRole);
        component.updateRoleEditor({configId: 5});
        component.saveRole();

        expect(api.saveRole).toHaveBeenCalledWith(undefined, {role: 'P_FA_CASH_V', configId: 3});
        expect(api.saveRole).toHaveBeenCalledWith(4, {role: 'AIDEN_FX', configId: 5});
        expect(component.roleEditor()).toBeUndefined();
    });

    it('does not save an incomplete role mapping', () => {
        component.startAddingRole();
        component.updateRoleEditor({role: 'AIDEN_FX'});
        component.saveRole();

        expect(api.saveRole).not.toHaveBeenCalled();
    });

    it('deletes a role mapping after confirmation', () => {
        component.roleDeletionCandidateId.set(4);
        fixture.detectChanges();
        expect(page.querySelector('.users__confirm')).not.toBeNull();

        component.removeRole(fxRole);

        expect(api.deleteRole).toHaveBeenCalledWith(4);
        expect(component.roleDeletionCandidateId()).toBeUndefined();
    });

    it('reports the reason given by the backend when saving fails', () => {
        api.saveUser.and.returnValue(throwError(() =>
            new HttpErrorResponse({status: 409, error: {detail: 'User A100001 already exists'}})));

        component.setDisabled(ann, true);

        expect(notifications.notifyError).toHaveBeenCalledWith('Users', 'User A100001 already exists');
        expect(component.busy()).toBeFalse();
    });

    it('reports a problem when users or roles cannot be loaded', () => {
        api.users.and.returnValue(throwError(() => new Error('offline')));
        api.roles.and.returnValue(throwError(() => new Error('offline')));

        component.ngOnInit();

        expect(notifications.notifyError).toHaveBeenCalledWith('Users', 'The users could not be loaded.');
        expect(notifications.notifyError).toHaveBeenCalledWith('Roles', 'The role mappings could not be loaded.');
    });
});
