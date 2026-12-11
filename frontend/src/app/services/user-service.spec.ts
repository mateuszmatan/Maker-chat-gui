import {provideHttpClient} from '@angular/common/http';
import {HttpTestingController, provideHttpClientTesting} from '@angular/common/http/testing';
import {TestBed} from '@angular/core/testing';
import {NotificationService} from './notification-service';
import {UserService} from './user-service';

describe('UserService', () => {
    let service: UserService;
    let http: HttpTestingController;
    let notifications: jasmine.SpyObj<NotificationService>;

    beforeEach(() => {
        notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['notifyError']);
        TestBed.configureTestingModule({
            providers: [
                provideHttpClient(),
                provideHttpClientTesting(),
                {provide: NotificationService, useValue: notifications},
            ],
        });
        service = TestBed.inject(UserService);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('starts with a blank user until the user data arrives', () => {
        expect(service.userData$.getValue()).toEqual({name: '#BLANK', domains: []});

        http.expectOne('/api/user/info').flush({name: 'ANN', domains: []});
    });

    it('publishes the signed-in user with the available domains', () => {
        const ann = {name: 'ANN', domains: [{id: 2, name: 'Foreign Exchange'}, {id: 3, name: 'Fund Accounting'}]};

        http.expectOne('/api/user/info').flush(ann);

        expect(service.userData$.getValue()).toEqual(ann);
    });

    it('reports a failure to load the user and keeps the blank user', () => {
        spyOn(console, 'log');

        http.expectOne('/api/user/info').flush('unavailable', {status: 503, statusText: 'Service Unavailable'});

        expect(notifications.notifyError).toHaveBeenCalledOnceWith('User Info Error', 'Unknown error occurred during fetching user data');
        expect(service.userData$.getValue().name).toBe('#BLANK');
    });
});
