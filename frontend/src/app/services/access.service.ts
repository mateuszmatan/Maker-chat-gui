import {HttpClient} from '@angular/common/http';
import {inject, Injectable} from '@angular/core';
import {CanActivateFn, Router} from '@angular/router';
import {Observable, of} from 'rxjs';
import {catchError, map, shareReplay} from 'rxjs/operators';
import {Access} from '../model/admin-model';

export type RestrictedArea = 'admin' | 'gpm';

const NO_ACCESS: Access = {lanId: '', admin: false, gpm: false, disabled: false};

@Injectable({providedIn: 'root'})
export class AccessService {
    readonly access$: Observable<Access> = inject(HttpClient).get<Access>('/api/access').pipe(
        catchError(() => of(NO_ACCESS)),
        shareReplay(1),
    );
}

export const requiresAccessTo = (area: RestrictedArea): CanActivateFn => () => {
    const router = inject(Router);
    return inject(AccessService).access$.pipe(map(access => access[area] || router.createUrlTree(['/chat'])));
};
