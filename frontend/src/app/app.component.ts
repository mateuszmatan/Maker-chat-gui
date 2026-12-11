import {Component, computed, inject} from '@angular/core';
import {toSignal} from '@angular/core/rxjs-interop';
import {RouterOutlet} from '@angular/router';
import {V6BusinessComponentsModule} from '@v6/v6-business-components';
import {v6RegisterIcons} from '@v6/v6-icons';
import {V6NavigationModule} from '@v6/v6-navigation';
import {SvgIconRegistryService} from 'angular-svg-icon';
import {map} from 'rxjs/operators';
import {environment} from '../environments/environment';
import {AccessService} from './services/access.service';
import {UserService} from './services/user-service';

const USER_NOT_LOADED = '#BLANK';
const CHAT_PAGE = {link: '/chat', title: 'Chat'};
const GPM_PAGE = {link: '/gpm', title: 'GPM', tooltip: 'Global Production Management'};
const ADMIN_PAGE = {link: '/admin', title: 'Admin', tooltip: 'Prompts, users and roles, metrics'};

@Component({
    selector: 'app-root',
    imports: [RouterOutlet, V6BusinessComponentsModule, V6NavigationModule],
    templateUrl: './app.component.html',
    styleUrls: ['./app.component.css']
})
export class AppComponent {
    readonly hubName = environment.hubName;
    readonly headerFooter = environment.commonHeaderFooter;
    readonly userName = toSignal(
        inject(UserService).userData$.pipe(map(user => user.name === USER_NOT_LOADED ? '' : user.name)),
        {initialValue: ''});
    private readonly access = toSignal(inject(AccessService).access$);
    readonly accessDisabled = computed(() => !!this.access()?.disabled);
    readonly pages = computed(() => [
        CHAT_PAGE,
        ...(this.access()?.gpm ? [GPM_PAGE] : []),
        ...(this.access()?.admin ? [ADMIN_PAGE] : []),
    ]);

    constructor() {
        v6RegisterIcons(inject(SvgIconRegistryService));
    }
}
