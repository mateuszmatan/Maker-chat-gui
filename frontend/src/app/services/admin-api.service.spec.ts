import {provideHttpClient} from '@angular/common/http';
import {HttpTestingController, provideHttpClientTesting} from '@angular/common/http/testing';
import {TestBed} from '@angular/core/testing';
import {AdminApiService} from './admin-api.service';
import {BackendServiceRequest} from '../model/admin-model';

describe('AdminApiService', () => {
    let api: AdminApiService;
    let http: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({providers: [provideHttpClient(), provideHttpClientTesting()]});
        api = TestBed.inject(AdminApiService);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('reads domains and the prompt versions of a domain', () => {
        api.domains().subscribe();
        api.promptVersions(2).subscribe();

        expect(http.expectOne('/api/admin/domains').request.method).toBe('GET');
        expect(http.expectOne('/api/admin/domains/2/prompts').request.method).toBe('GET');
    });

    it('adds, changes and deletes domains', () => {
        const domain = {name: 'Securities Lending', enabled: false};
        api.addDomain(domain).subscribe();
        api.editDomain(4, domain).subscribe();
        api.deleteDomain(4).subscribe();

        expect(http.expectOne({method: 'POST', url: '/api/admin/domains'}).request.body).toEqual(domain);
        expect(http.expectOne({method: 'PUT', url: '/api/admin/domains/4'}).request.body).toEqual(domain);
        http.expectOne({method: 'DELETE', url: '/api/admin/domains/4'});
    });

    it('adds, edits, activates and deletes prompt versions', () => {
        const prompt = {prompt: 'Answer with SQL', activate: true};
        api.addPrompt(2, prompt).subscribe();
        api.editPrompt(7, prompt).subscribe();
        api.activatePrompt(7).subscribe();
        api.deletePrompt(7).subscribe();

        const added = http.expectOne({method: 'POST', url: '/api/admin/domains/2/prompts'});
        const edited = http.expectOne({method: 'PUT', url: '/api/admin/prompts/7'});
        expect(added.request.body).toEqual(prompt);
        expect(edited.request.body).toEqual(prompt);
        http.expectOne({method: 'PUT', url: '/api/admin/prompts/7/active'});
        http.expectOne({method: 'DELETE', url: '/api/admin/prompts/7'});
    });

    it('reads the status of the services', () => {
        api.services().subscribe();

        expect(http.expectOne('/api/admin/services').request.method).toBe('GET');
    });

    it('reads, adds, changes and removes the backend services', () => {
        const service: BackendServiceRequest = {
            name: 'KDB service', type: 'SQL', domainId: 2, endpointUrl: 'http://kdb.example/api/kdb/query',
            healthUrl: '/actuator/health', port: 8082,
        };

        api.backendServices().subscribe();
        api.addBackendService(service).subscribe();
        api.editBackendService(5, service).subscribe();
        api.deleteBackendService(5).subscribe();

        http.expectOne({method: 'GET', url: '/api/admin/backend-services'});
        expect(http.expectOne({method: 'POST', url: '/api/admin/backend-services'}).request.body).toEqual(service);
        expect(http.expectOne({method: 'PUT', url: '/api/admin/backend-services/5'}).request.body).toEqual(service);
        http.expectOne({method: 'DELETE', url: '/api/admin/backend-services/5'});
    });

    it('asks for metrics of a period given as calendar days', () => {
        api.metrics(new Date(2026, 10, 12), new Date(2026, 11, 11)).subscribe();

        const request = http.expectOne(candidate => candidate.url === '/api/admin/metrics').request;
        expect(request.params.get('from')).toBe('2026-11-12');
        expect(request.params.get('to')).toBe('2026-12-11');
    });
});
