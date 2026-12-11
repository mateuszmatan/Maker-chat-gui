import {Component} from '@angular/core';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {ModalComponent} from './modal.component';

@Component({
    imports: [ModalComponent],
    template: `
        <app-modal title="Edit user" [wide]="wide" [fullWidth]="fullWidth" (closed)="closedTimes = closedTimes + 1">
            <p class="projected-body">Body</p>
            <button modalFooter type="button" class="projected-action">Save</button>
        </app-modal>
    `,
})
class ModalHostComponent {
    wide = false;
    fullWidth = false;
    closedTimes = 0;
}

describe('ModalComponent', () => {
    let fixture: ComponentFixture<ModalHostComponent>;
    let page: HTMLElement;

    beforeEach(() => {
        fixture = TestBed.createComponent(ModalHostComponent);
        fixture.detectChanges();
        page = fixture.nativeElement;
    });

    it('shows the title, the body and the footer actions', () => {
        expect(page.querySelector('.modal-title')?.textContent).toBe('Edit user');
        expect(page.querySelector('.modal-body .projected-body')).not.toBeNull();
        expect(page.querySelector('.modal-footer .projected-action')).not.toBeNull();
        expect(page.querySelector('.modal-dialog')?.classList).toContain('modal-lg');
    });

    it('can be wide', () => {
        fixture.componentInstance.wide = true;
        fixture.detectChanges();

        expect(page.querySelector('.modal-dialog')?.classList).toContain('modal-xl');
    });

    it('can use the whole width of the window', () => {
        fixture.componentInstance.fullWidth = true;
        fixture.detectChanges();

        expect(page.querySelector('.modal-dialog')?.classList).toContain('modal-full');
        expect(page.querySelector('.modal-dialog')?.classList).toContain('modal-xl');
        expect(page.querySelector('.modal-dialog')?.classList).not.toContain('modal-lg');
    });

    it('closes on the close button, on Escape and on a click outside the dialog', () => {
        page.querySelector<HTMLButtonElement>('.btn-close')?.click();
        document.dispatchEvent(new KeyboardEvent('keydown', {key: 'Escape'}));
        page.querySelector<HTMLElement>('.modal')?.click();

        expect(fixture.componentInstance.closedTimes).toBe(3);
    });

    it('stays open on a click inside the dialog', () => {
        page.querySelector<HTMLElement>('.modal-body')?.click();

        expect(fixture.componentInstance.closedTimes).toBe(0);
    });
});
