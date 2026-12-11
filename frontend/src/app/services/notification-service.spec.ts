import {TestBed} from '@angular/core/testing';
import {V6GlobalToastService, V6MessageType} from '@v6/v6-toast';
import {NotificationService} from './notification-service';

describe('NotificationService', () => {
    it('shows an error toast that expires after five seconds', () => {
        const toasts = jasmine.createSpyObj<V6GlobalToastService>('V6GlobalToastService', ['addNotification']);
        TestBed.configureTestingModule({providers: [{provide: V6GlobalToastService, useValue: toasts}]});

        TestBed.inject(NotificationService).notifyError('Data Fetch Error', 'Chat History could not be loaded');

        expect(toasts.addNotification).toHaveBeenCalledTimes(1);
        expect(toasts.addNotification.calls.mostRecent().args[0]).toEqual(jasmine.objectContaining({
            type: V6MessageType.ERROR,
            title: 'Data Fetch Error',
            message: 'Chat History could not be loaded',
            expiration: 5000,
        }));
    });
});
