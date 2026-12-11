import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { By } from '@angular/platform-browser';

import { AppComponent } from './app.component';

describe('AppComponent (standalone)', () => {
    beforeEach(async () => {
        await TestBed.configureTestingModule({
            imports: [AppComponent],
            providers: [provideRouter([])]
        }).compileComponents();
    });

    it('should create the app and render header with logo', () => {
        const fixture = TestBed.createComponent(AppComponent);
        const app = fixture.componentInstance;
        expect(app).toBeTruthy();

        fixture.detectChanges();
        const header = fixture.debugElement.query(By.css('.app-header'));
        const logo = fixture.debugElement.query(By.css('.app-logo'));
        const brand = fixture.debugElement.query(By.css('.brand'));
        expect(header).toBeTruthy();
        expect(logo).toBeTruthy();
        expect(brand.nativeElement.textContent).toContain('MakerChat');
    });

    it('should render a router-outlet', () => {
        const fixture = TestBed.createComponent(AppComponent);
        fixture.detectChanges();
        const outlet = fixture.debugElement.query(By.css('router-outlet'));
        expect(outlet).toBeTruthy();
    });
});