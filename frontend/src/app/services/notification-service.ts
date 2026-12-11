import { V6GlobalToastService, V6MessageType, V6ToastOptions } from '@v6/v6-toast';
import { inject, Injectable } from '@angular/core';

@Injectable({
  providedIn: 'root',
})
export class NotificationService {
    private readonly toastService = inject(V6GlobalToastService);

    public notifyError(message: string, description: string): void {
        this.toastService.addNotification({
            type: V6MessageType.ERROR,
            title: message,
            message: description,
            expiration: 5000,
        } as V6ToastOptions);
    }
}
