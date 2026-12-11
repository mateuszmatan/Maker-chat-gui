import {Component, HostListener, input, output} from '@angular/core';

@Component({
    selector: 'app-modal',
    templateUrl: './modal.component.html',
    styleUrl: './modal.component.css',
})
export class ModalComponent {
    readonly title = input.required<string>();
    readonly wide = input(false);
    readonly fullWidth = input(false);
    readonly closed = output<void>();

    @HostListener('document:keydown.escape')
    close(): void {
        this.closed.emit();
    }

    closeWhenBackdropClicked(click: MouseEvent): void {
        if (click.target === click.currentTarget) {
            this.close();
        }
    }
}
