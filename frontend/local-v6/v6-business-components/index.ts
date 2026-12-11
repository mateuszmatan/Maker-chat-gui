import {Component, input, NgModule} from '@angular/core';

@Component({
    selector: 'v6-common-header',
    template: `
        <header class="v6-common-header">
            <img class="v6-common-header__logo" src="assets/bbh-logo.svg" alt="Brown Brothers Harriman"/>
            <span class="v6-common-header__hub">{{ hubName() }}</span>
            @if (userName()) {
                <span class="v6-common-header__user">
                    <img src="assets/profile.svg" alt="" width="21" height="21"/>
                    {{ userName() }}
                </span>
            }
        </header>
    `,
})
export class V6CommonHeaderComponent {
    tenant = input<string>('');
    hubName = input<string>('');
    userName = input<string>('');
}

@Component({
    selector: 'v6-common-footer',
    template: `
        <footer class="v6-common-footer">
            <span>{{ hostApp() }} · local build outside the BBH network</span>
            @if (footerLinkUrl()) {
                <a [href]="footerLinkUrl()" target="_blank" rel="noopener">{{ tenant() || 'Home' }}</a>
            }
        </footer>
    `,
})
export class V6CommonFooterComponent {
    tenant = input<string>('');
    footerLinkUrl = input<string>('');
    hostApp = input<string>('');
}

@NgModule({
    imports: [V6CommonHeaderComponent, V6CommonFooterComponent],
    exports: [V6CommonHeaderComponent, V6CommonFooterComponent],
})
export class V6BusinessComponentsModule {
}
