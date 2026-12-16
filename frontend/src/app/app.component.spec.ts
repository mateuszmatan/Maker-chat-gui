import {provideHttpClient} from '@angular/common/http';
import {provideHttpClientTesting} from '@angular/common/http/testing';
import {NO_ERRORS_SCHEMA} from '@angular/core';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {provideRouter, RouterOutlet} from '@angular/router';
import {provideAngularSvgIcon} from 'angular-svg-icon';
import {BehaviorSubject, of} from 'rxjs';
import {AppComponent} from './app.component';
import {Access} from './model/admin-model';
import {UserInfo} from './model/chat-history-model';
import {AccessService} from './services/access.service';
import {UserService} from './services/user-service';

describe('AppComponent', () => {
    let fixture: ComponentFixture<AppComponent>;
    const userData$ = new BehaviorSubject<UserInfo>({name: '#BLANK', domains: []});

    const render = (access: Access): HTMLElement => {
        TestBed.configureTestingModule({
            providers: [
                provideRouter([]),
                provideHttpClient(),
                provideHttpClientTesting(),
                provideAngularSvgIcon(),
                {provide: AccessService, useValue: {access$: of(access)}},
                {provide: UserService, useValue: {userData$}},
            ],
        }).overrideComponent(AppComponent, {set: {imports: [RouterOutlet], schemas: [NO_ERRORS_SCHEMA]}});
        fixture = TestBed.createComponent(AppComponent);
        fixture.detectChanges();
        return fixture.nativeElement;
    };

    const pageTitles = (page: HTMLElement): string[] =>
        ((page.querySelector('v6-navigation') as unknown as { pages: { title: string }[] } | null)?.pages ?? [])
            .map(navigationPage => navigationPage.title);

    it('shows the chat without navigation tabs to a user without further permissions', () => {
        const page = render({lanId: 'A1', admin: false, gpm: false});

        expect(page.querySelector('v6-navigation')).toBeNull();
        expect(page.querySelector('router-outlet')).not.toBeNull();
    });

    it('offers the GPM tab to a GPM user', () => {
        const page = render({lanId: 'A1', admin: false, gpm: true});

        expect(pageTitles(page)).toEqual(['Chat', 'GPM']);
    });

    it('offers separate GPM and Admin tabs to an administrator', () => {
        const page = render({lanId: 'A1', admin: true, gpm: true});

        expect(pageTitles(page)).toEqual(['Chat', 'GPM', 'Admin']);
    });

    it('adds no tooltip marks to the navigation tabs', () => {
        const page = render({lanId: 'A1', admin: true, gpm: true});
        const pages = (page.querySelector('v6-navigation') as unknown as { pages: object[] }).pages;

        expect(pages.map(navigationPage => Object.keys(navigationPage))).toEqual([['link', 'title'], ['link', 'title'], ['link', 'title']]);
    });

    it('creates the common header once, as soon as the user name is known', () => {
        userData$.next({name: '#BLANK', domains: []});
        const page = render({lanId: 'A1', admin: false, gpm: false});

        expect(page.querySelector('v6-common-header-business')).toBeNull();
        expect(page.querySelector('v6-common-footer-business')).not.toBeNull();

        userData$.next({name: 'ANN', domains: []});
        fixture.detectChanges();
        const headers = page.querySelectorAll('v6-common-header-business');
        const header = headers[0] as unknown as { hubName: string; userName: string };

        expect(headers.length).toBe(1);
        expect(header.hubName).toBe('AIden');
        expect(header.userName).toBe('ANN');
    });
});
