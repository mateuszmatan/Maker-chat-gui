import {provideHttpClient} from '@angular/common/http';
import {provideHttpClientTesting} from '@angular/common/http/testing';
import {TestBed} from '@angular/core/testing';
import {provideRouter, Router} from '@angular/router';
import {RouterTestingHarness} from '@angular/router/testing';
import {of} from 'rxjs';
import {AdminComponent} from './admin/admin.component';
import {routes} from './app.routes';
import {ChatComponent} from './chat/chat.component';
import {GpmComponent} from './gpm/gpm.component';
import {Access} from './model/admin-model';
import {AccessService} from './services/access.service';
import {NotificationService} from './services/notification-service';

describe('Application routes', () => {
    const chatUser: Access = {lanId: 'A100001', admin: false, gpm: false, disabled: false};
    const gpmUser: Access = {...chatUser, gpm: true};
    const administrator: Access = {...chatUser, admin: true, gpm: true};

    const open = async (url: string, access: Access): Promise<{ url: string; page: unknown }> => {
        TestBed.configureTestingModule({
            providers: [
                provideRouter(routes),
                provideHttpClient(),
                provideHttpClientTesting(),
                {provide: AccessService, useValue: {access$: of(access)}},
                {provide: NotificationService, useValue: jasmine.createSpyObj<NotificationService>('NotificationService', ['notifyError'])},
            ],
        });
        [ChatComponent, GpmComponent, AdminComponent].forEach(page => TestBed.overrideTemplate(page, ''));
        const harness = await RouterTestingHarness.create();
        const page = await harness.navigateByUrl(url);
        return {url: TestBed.inject(Router).url, page};
    };

    it('opens the chat as the start page', async () => {
        const opened = await open('/', chatUser);

        expect(opened.url).toBe('/chat');
        expect(opened.page).toBeInstanceOf(ChatComponent);
    });

    it('sends an unknown address to the chat', async () => {
        expect((await open('/reports/monthly', administrator)).url).toBe('/chat');
    });

    it('opens Global Production Management for a GPM user and keeps the linked event', async () => {
        const opened = await open('/gpm?eventId=71', gpmUser);

        expect(opened.url).toBe('/gpm?eventId=71');
        expect(opened.page).toBeInstanceOf(GpmComponent);
    });

    it('opens the administration for an administrator', async () => {
        const opened = await open('/admin', administrator);

        expect(opened.url).toBe('/admin');
        expect(opened.page).toBeInstanceOf(AdminComponent);
    });

    it('keeps Global Production Management and the administration apart: a GPM user cannot open the administration', async () => {
        expect((await open('/admin', gpmUser)).url).toBe('/chat');
    });

    it('sends a user without permissions from both restricted pages to the chat', async () => {
        expect((await open('/gpm', chatUser)).url).toBe('/chat');
        TestBed.resetTestingModule();
        expect((await open('/admin', chatUser)).url).toBe('/chat');
    });
});
