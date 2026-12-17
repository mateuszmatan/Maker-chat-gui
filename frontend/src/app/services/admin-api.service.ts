import {HttpClient} from '@angular/common/http';
import {inject, Injectable} from '@angular/core';
import {Observable} from 'rxjs';
import {
    BackendService,
    BackendServiceRequest,
    DomainInfo,
    DomainRequest,
    Metrics,
    PromptRequest,
    PromptVersion,
    ServiceStatus,
} from '../model/admin-model';
import {isoDate} from '../shared/format';

const API = '/api/admin';

@Injectable({providedIn: 'root'})
export class AdminApiService {
    private readonly http = inject(HttpClient);

    domains(): Observable<DomainInfo[]> {
        return this.http.get<DomainInfo[]>(`${API}/domains`);
    }

    addDomain(request: DomainRequest): Observable<DomainInfo> {
        return this.http.post<DomainInfo>(`${API}/domains`, request);
    }

    editDomain(id: number, request: DomainRequest): Observable<DomainInfo> {
        return this.http.put<DomainInfo>(`${API}/domains/${id}`, request);
    }

    deleteDomain(id: number): Observable<void> {
        return this.http.delete<void>(`${API}/domains/${id}`);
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

    metrics(from: Date, to: Date): Observable<Metrics> {
        return this.http.get<Metrics>(`${API}/metrics`, {params: {from: isoDate(from), to: isoDate(to)}});
    }

    services(): Observable<ServiceStatus[]> {
        return this.http.get<ServiceStatus[]>(`${API}/services`);
    }

    backendServices(): Observable<BackendService[]> {
        return this.http.get<BackendService[]>(`${API}/backend-services`);
    }

    addBackendService(request: BackendServiceRequest): Observable<BackendService> {
        return this.http.post<BackendService>(`${API}/backend-services`, request);
    }

    editBackendService(id: number, request: BackendServiceRequest): Observable<BackendService> {
        return this.http.put<BackendService>(`${API}/backend-services/${id}`, request);
    }

    deleteBackendService(id: number): Observable<void> {
        return this.http.delete<void>(`${API}/backend-services/${id}`);
    }
}
