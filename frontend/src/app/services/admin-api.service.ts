import {HttpClient} from '@angular/common/http';
import {inject, Injectable} from '@angular/core';
import {Observable} from 'rxjs';
import {
    AdminUser,
    AdminUserRequest,
    DomainInfo,
    Metrics,
    PromptRequest,
    PromptVersion,
    RoleMapping,
    RoleMappingRequest,
} from '../model/admin-model';
import {isoDate} from '../shared/format';

const API = '/api/admin';

@Injectable({providedIn: 'root'})
export class AdminApiService {
    private readonly http = inject(HttpClient);

    domains(): Observable<DomainInfo[]> {
        return this.http.get<DomainInfo[]>(`${API}/domains`);
    }

    promptVersions(domainId: number): Observable<PromptVersion[]> {
        return this.http.get<PromptVersion[]>(`${API}/domains/${domainId}/prompts`);
    }

    addPrompt(domainId: number, request: PromptRequest): Observable<PromptVersion> {
        return this.http.post<PromptVersion>(`${API}/domains/${domainId}/prompts`, request);
    }

    editPrompt(id: number, request: PromptRequest): Observable<PromptVersion> {
        return this.http.put<PromptVersion>(`${API}/prompts/${id}`, request);
    }

    activatePrompt(id: number): Observable<PromptVersion> {
        return this.http.put<PromptVersion>(`${API}/prompts/${id}/active`, null);
    }

    deletePrompt(id: number): Observable<void> {
        return this.http.delete<void>(`${API}/prompts/${id}`);
    }

    users(): Observable<AdminUser[]> {
        return this.http.get<AdminUser[]>(`${API}/users`);
    }

    saveUser(id: number | undefined, request: AdminUserRequest): Observable<AdminUser> {
        return id === undefined ? this.http.post<AdminUser>(`${API}/users`, request)
            : this.http.put<AdminUser>(`${API}/users/${id}`, request);
    }

    roles(): Observable<RoleMapping[]> {
        return this.http.get<RoleMapping[]>(`${API}/roles`);
    }

    saveRole(id: number | undefined, request: RoleMappingRequest): Observable<RoleMapping> {
        return id === undefined ? this.http.post<RoleMapping>(`${API}/roles`, request)
            : this.http.put<RoleMapping>(`${API}/roles/${id}`, request);
    }

    deleteRole(id: number): Observable<void> {
        return this.http.delete<void>(`${API}/roles/${id}`);
    }

    metrics(from: Date, to: Date): Observable<Metrics> {
        return this.http.get<Metrics>(`${API}/metrics`, {params: {from: isoDate(from), to: isoDate(to)}});
    }
}
