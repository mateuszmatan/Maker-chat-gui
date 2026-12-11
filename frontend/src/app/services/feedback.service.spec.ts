import {provideHttpClient} from '@angular/common/http';
import {HttpTestingController, provideHttpClientTesting} from '@angular/common/http/testing';
import {TestBed} from '@angular/core/testing';
import {FeedbackService} from './feedback.service';

describe('FeedbackService', () => {
    let service: FeedbackService;
    let http: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({providers: [provideHttpClient(), provideHttpClientTesting()]});
        service = TestBed.inject(FeedbackService);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('loads the reasons offered for negative feedback', () => {
        const reasons = [{reasonId: 1, reasonName: 'Wrong result'}, {reasonId: 2, reasonName: 'Missing information'}];
        let loaded: unknown;

        service.getReasons().subscribe(answer => loaded = answer);
        const request = http.expectOne('/api/feedback/reasons');
        request.flush(reasons);

        expect(request.request.method).toBe('GET');
        expect(loaded).toEqual(reasons);
    });

    it('posts feedback and passes on the whole text response', () => {
        const feedback = {eventId: 4581, isPositive: false, issueReasonId: 2, comment: 'Totals are missing'};
        let status = 0;
        let body: string | null = null;

        service.submitFeedback(feedback).subscribe(response => {
            status = response.status;
            body = response.body;
        });
        const request = http.expectOne('/api/feedback');
        request.flush('Thanks for your feedback', {status: 201, statusText: 'Created'});

        expect(request.request.method).toBe('POST');
        expect(request.request.body).toEqual(feedback);
        expect(request.request.responseType).toBe('text');
        expect(status).toBe(201);
        expect(body as string | null).toBe('Thanks for your feedback');
    });
});
