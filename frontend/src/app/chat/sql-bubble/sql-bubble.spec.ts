import {ComponentFixture, TestBed} from '@angular/core/testing';
import {SqlBubble} from './sql-bubble';

describe('SqlBubble', () => {
    let fixture: ComponentFixture<SqlBubble>;
    let page: HTMLElement;

    const toggle = (): void => {
        (page.querySelector('.toggle-btn') as HTMLButtonElement).click();
        fixture.detectChanges();
    };
    const isOpen = (): boolean => (page.querySelector('.sql-dropdown') as HTMLElement).classList.contains('show');

    beforeEach(() => {
        fixture = TestBed.createComponent(SqlBubble);
        fixture.componentInstance.sqlCode = 'SELECT pair, trades FROM fx_trades';
        fixture.detectChanges();
        page = fixture.nativeElement;
    });

    it('keeps the SQL collapsed until it is asked for', () => {
        expect(page.querySelector('code')?.textContent).toBe('SELECT pair, trades FROM fx_trades');
        expect(isOpen()).toBeFalse();
    });

    it('opens and closes the SQL with the toggle button', () => {
        toggle();
        expect(isOpen()).toBeTrue();
        expect(page.querySelector('.toggle-btn')?.classList.contains('open')).toBeTrue();

        toggle();
        expect(isOpen()).toBeFalse();
    });
});
