import {provideHttpClient} from '@angular/common/http';
import {HttpTestingController, provideHttpClientTesting} from '@angular/common/http/testing';
import {TestBed} from '@angular/core/testing';
import {ActivatedRouteSnapshot, provideRouter, RouterStateSnapshot, UrlTree} from '@angular/router';
import {firstValueFrom, Observable} from 'rxjs';
import {Access} from '../model/admin-model';
import {AccessService, requiresAccessTo, RestrictedArea} from './access.service';

describe('AccessService', () => {
    let http: HttpTestingController;

    const gpmOnly: Access = {lanId: 'A100001', admin: false, gpm: true, disabled: false};

    const guardResult = (area: RestrictedArea): Promise<boolean | UrlTree> => firstValueFrom(TestBed.runInInjectionContext(() =>
        requiresAccessTo(area)({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot)) as Observable<boolean | UrlTree>);

    beforeEach(() => {
        TestBed.configureTestingModule({providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]});
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('asks the backend once and shares the answer', async () => {
        const service = TestBed.inject(AccessService);
        const first = firstValueFrom(service.access$);
        const second = firstValueFrom(service.access$);

        http.expectOne('/api/access').flush(gpmOnly);

        expect(await first).toEqual(gpmOnly);
        expect(await second).toEqual(gpmOnly);
    });

    it('treats a failed request as no access', async () => {
        const access = firstValueFrom(TestBed.inject(AccessService).access$);

        http.expectOne('/api/access').flush('unavailable', {status: 503, statusText: 'Service Unavailable'});

        expect(await access).toEqual({lanId: '', admin: false, gpm: false, disabled: false});
    });

    it('opens a restricted page for a permitted user', async () => {
        const allowed = guardResult('gpm');

        http.expectOne('/api/access').flush(gpmOnly);

        expect(await allowed).toBeTrue();
    });

    it('sends a user without the permission back to the chat', async () => {
        const refused = guardResult('admin');

        http.expectOne('/api/access').flush(gpmOnly);

        expect(String(await refused)).toBe('/chat');
    });
});
