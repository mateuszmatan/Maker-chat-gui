import {Component, inject, OnInit, signal} from '@angular/core';
import {FormsModule} from '@angular/forms';
import {Observable} from 'rxjs';
import {AdminUser, RoleMapping} from '../../model/admin-model';
import {AdminApiService} from '../../services/admin-api.service';
import {NotificationService} from '../../services/notification-service';
import {apiErrorDetail} from '../../shared/format';
import {ModalComponent} from '../../shared/modal/modal.component';

interface UserEditor {
    id?: number;
    lanId: string;
    name: string;
    permissions: string;
    disabled: boolean;
}

interface RoleEditor {
    id?: number;
    role: string;
    configId: number | null;
}

const PERMISSION_SEPARATOR = ',';

export const parsePermissions = (text: string): string[] =>
    [...new Set(text.split(PERMISSION_SEPARATOR).map(permission => permission.trim()).filter(Boolean))];

@Component({
    selector: 'app-users',
    imports: [FormsModule, ModalComponent],
    templateUrl: './users.component.html',
    styleUrl: './users.component.css',
})
export class UsersComponent implements OnInit {
    private readonly api = inject(AdminApiService);
    private readonly notifications = inject(NotificationService);

    readonly users = signal<AdminUser[]>([]);
    readonly roles = signal<RoleMapping[]>([]);
    readonly userEditor = signal<UserEditor | undefined>(undefined);
    readonly roleEditor = signal<RoleEditor | undefined>(undefined);
    readonly roleDeletionCandidateId = signal<number | undefined>(undefined);
    readonly busy = signal(false);

    ngOnInit(): void {
        this.loadUsers();
        this.loadRoles();
    }

    startAddingUser(): void {
        this.userEditor.set({lanId: '', name: '', permissions: '', disabled: false});
    }

    startEditingUser(user: AdminUser): void {
        this.userEditor.set({
            id: user.id,
            lanId: user.lanId,
            name: user.name ?? '',
            permissions: user.permissions.join(`${PERMISSION_SEPARATOR} `),
            disabled: user.disabled,
        });
    }

    updateUserEditor(change: Partial<UserEditor>): void {
        this.userEditor.update(editor => editor && {...editor, ...change});
    }

    saveUser(): void {
        const editor = this.userEditor();
        if (!editor || !editor.lanId.trim()) {
            return;
        }
        const request = {
            lanId: editor.lanId.trim(),
            name: editor.name.trim() || null,
            permissions: parsePermissions(editor.permissions),
            disabled: editor.disabled,
        };
        this.run(this.api.saveUser(editor.id, request), 'Users', 'The user could not be saved.', () => {
            this.userEditor.set(undefined);
            this.loadUsers();
        });
    }

    setDisabled(user: AdminUser, disabled: boolean): void {
        const {id, ...current} = user;
        this.run(this.api.saveUser(id, {...current, disabled}), 'Users', 'The user could not be updated.', () => this.loadUsers());
    }

    startAddingRole(): void {
        this.roleEditor.set({role: '', configId: null});
    }

    startEditingRole(role: RoleMapping): void {
        this.roleEditor.set({...role});
    }

    updateRoleEditor(change: Partial<RoleEditor>): void {
        this.roleEditor.update(editor => editor && {...editor, ...change});
    }

    saveRole(): void {
        const editor = this.roleEditor();
        if (!editor || !editor.role.trim() || editor.configId === null) {
            return;
        }
        this.run(this.api.saveRole(editor.id, {role: editor.role.trim(), configId: editor.configId}), 'Roles',
            'The role mapping could not be saved.', () => {
                this.roleEditor.set(undefined);
                this.loadRoles();
            });
    }

    removeRole(role: RoleMapping): void {
        this.run(this.api.deleteRole(role.id), 'Roles', 'The role mapping could not be deleted.', () => {
            this.roleDeletionCandidateId.set(undefined);
            this.loadRoles();
        });
    }

    private run(change: Observable<unknown>, area: string, failureMessage: string, afterSuccess: () => void): void {
        this.busy.set(true);
        change.subscribe({
            next: () => {
                this.busy.set(false);
                afterSuccess();
            },
            error: failure => {
                this.busy.set(false);
                this.notifications.notifyError(area, apiErrorDetail(failure, failureMessage));
            },
        });
    }

    private loadUsers(): void {
        this.api.users().subscribe({
            next: users => this.users.set(users),
            error: failure => this.notifications.notifyError('Users', apiErrorDetail(failure, 'The users could not be loaded.')),
        });
    }

    private loadRoles(): void {
        this.api.roles().subscribe({
            next: roles => this.roles.set(roles),
            error: failure => this.notifications.notifyError('Roles', apiErrorDetail(failure, 'The role mappings could not be loaded.')),
        });
    }
}
