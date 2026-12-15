import {provideHttpClient} from '@angular/common/http';
import {HttpTestingController, provideHttpClientTesting} from '@angular/common/http/testing';
import {TestBed} from '@angular/core/testing';
import {GpmApiService} from './gpm-api.service';

describe('GpmApiService', () => {
    let api: GpmApiService;
    let http: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({providers: [provideHttpClient(), provideHttpClientTesting()]});
        api = TestBed.inject(GpmApiService);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('sends filters, paging and sorting as query parameters', () => {
        api.events({
            lanId: ' a100 ',
            prompt: ' volume ',
            from: new Date(2026, 10, 12),
            to: new Date(2026, 11, 11),
            failedOnly: true,
            page: 2,
            size: 50,
            sort: 'durationMs',
            descending: false,
        }).subscribe();

        const parameters = http.expectOne(candidate => candidate.url === '/api/gpm/events').request.params;
        expect(parameters.get('lanId')).toBe('a100');
        expect(parameters.get('prompt')).toBe('volume');
        expect(parameters.get('from')).toBe('2026-11-12');
        expect(parameters.get('to')).toBe('2026-12-11');
        expect(parameters.get('failedOnly')).toBe('true');
        expect(parameters.get('page')).toBe('2');
        expect(parameters.get('size')).toBe('50');
        expect(parameters.get('sort')).toBe('durationMs');
        expect(parameters.get('descending')).toBe('false');
    });

    it('reads the stages of one event', () => {
        api.details(71).subscribe();

        expect(http.expectOne('/api/gpm/events/71').request.method).toBe('GET');
    });

    it('reads the status of the services', () => {
        api.services().subscribe();

        expect(http.expectOne('/api/gpm/services').request.method).toBe('GET');
    });
});
