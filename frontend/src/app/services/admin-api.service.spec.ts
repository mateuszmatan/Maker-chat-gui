import {provideHttpClient} from '@angular/common/http';
import {HttpTestingController, provideHttpClientTesting} from '@angular/common/http/testing';
import {TestBed} from '@angular/core/testing';
import {AdminApiService} from './admin-api.service';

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

    it('creates a user without an id and updates one with an id', () => {
        const user = {lanId: 'A100001', name: 'Ann', permissions: ['gpm'], disabled: false};
        api.users().subscribe();
        api.saveUser(undefined, user).subscribe();
        api.saveUser(5, user).subscribe();

        http.expectOne({method: 'GET', url: '/api/admin/users'});
        expect(http.expectOne({method: 'POST', url: '/api/admin/users'}).request.body).toEqual(user);
        expect(http.expectOne({method: 'PUT', url: '/api/admin/users/5'}).request.body).toEqual(user);
    });

    it('creates, updates and deletes role mappings', () => {
        const role = {role: 'AIDEN_FX', configId: 2};
        api.roles().subscribe();
        api.saveRole(undefined, role).subscribe();
        api.saveRole(3, role).subscribe();
        api.deleteRole(3).subscribe();

        http.expectOne({method: 'GET', url: '/api/admin/roles'});
        expect(http.expectOne({method: 'POST', url: '/api/admin/roles'}).request.body).toEqual(role);
        expect(http.expectOne({method: 'PUT', url: '/api/admin/roles/3'}).request.body).toEqual(role);
        http.expectOne({method: 'DELETE', url: '/api/admin/roles/3'});
    });

    it('asks for metrics of a period given as calendar days', () => {
        api.metrics(new Date(2026, 10, 12), new Date(2026, 11, 11)).subscribe();

        const request = http.expectOne(candidate => candidate.url === '/api/admin/metrics').request;
        expect(request.params.get('from')).toBe('2026-11-12');
        expect(request.params.get('to')).toBe('2026-12-11');
    });
});
