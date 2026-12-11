import {DOCUMENT, inject, Injectable} from '@angular/core';

export enum V6MessageType {
    SUCCESS = 'success',
    INFO = 'info',
    WARNING = 'warning',
    ERROR = 'error',
}

export interface V6ToastOptions {
    type: V6MessageType;
    title: string;
    message: string;
    expiration?: number;
}

const CONTAINER_ID = 'v6-toast-container';
const DEFAULT_EXPIRATION_MS = 5000;

@Injectable({providedIn: 'root'})
export class V6GlobalToastService {
    private readonly document = inject(DOCUMENT);

    addNotification(options: V6ToastOptions): void {
        const toast = this.document.createElement('div');
        toast.className = `v6-toast v6-toast--${options.type}`;
        toast.setAttribute('role', 'alert');
        toast.append(this.textElement('strong', options.title), this.textElement('span', options.message));
        this.container().append(toast);
        setTimeout(() => toast.remove(), options.expiration ?? DEFAULT_EXPIRATION_MS);
    }

    private textElement(tag: string, text: string): HTMLElement {
        const element = this.document.createElement(tag);
        element.textContent = text;
        return element;
    }

    private container(): HTMLElement {
        const existing = this.document.getElementById(CONTAINER_ID);
        if (existing) {
            return existing;
        }
        const created = this.document.createElement('div');
        created.id = CONTAINER_ID;
        this.document.body.append(created);
        return created;
    }
}
