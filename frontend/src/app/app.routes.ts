import {Routes} from '@angular/router';
import {ChatComponent} from './chat/chat.component';
import {ResultComponent} from './result/result.component';
import {requiresAccessTo} from './services/access.service';

export const routes: Routes = [
    {path: '', pathMatch: 'full', redirectTo: 'chat'},
    {path: 'chat', component: ChatComponent},
    {path: 'result', component: ResultComponent},
    {
        path: 'gpm',
        canActivate: [requiresAccessTo('gpm')],
        loadComponent: () => import('./gpm/gpm.component').then(module => module.GpmComponent),
    },
    {
        path: 'admin',
        canActivate: [requiresAccessTo('admin')],
        loadComponent: () => import('./admin/admin.component').then(module => module.AdminComponent),
    },
    {path: '**', redirectTo: 'chat'},
];
