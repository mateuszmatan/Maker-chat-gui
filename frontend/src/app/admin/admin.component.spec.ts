import {NO_ERRORS_SCHEMA} from '@angular/core';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {By} from '@angular/platform-browser';
import {AdminComponent} from './admin.component';

describe('AdminComponent', () => {
    let fixture: ComponentFixture<AdminComponent>;
    let page: HTMLElement;

    beforeEach(() => {
        TestBed.overrideComponent(AdminComponent, {set: {imports: [], schemas: [NO_ERRORS_SCHEMA]}});
        fixture = TestBed.createComponent(AdminComponent);
        fixture.detectChanges();
        page = fixture.nativeElement;
    });

    const selectTab = (selection: unknown): void => {
        fixture.debugElement.query(By.css('v6-table-tabs')).triggerEventHandler('selectionChanged', selection);
        fixture.detectChanges();
    };

    it('starts on the prompts section with three tabs', () => {
        expect(fixture.componentInstance.tabs.map(tab => tab.label)).toEqual(['Prompts', 'Users and roles', 'Metrics']);
        expect(page.querySelector('app-prompts')).not.toBeNull();
        expect(page.querySelector('app-users')).toBeNull();
    });

    it('shows users and roles when the second tab is selected', () => {
        selectTab(1);

        expect(page.querySelector('app-users')).not.toBeNull();
        expect(page.querySelector('app-prompts')).toBeNull();
    });

    it('shows metrics when the tab component reports the selection as an object', () => {
        selectTab({index: 2});

        expect(page.querySelector('app-metrics')).not.toBeNull();
    });
});
