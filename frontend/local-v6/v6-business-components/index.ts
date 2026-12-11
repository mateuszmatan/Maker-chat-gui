import {Component, input, NgModule} from '@angular/core';

@Component({
    selector: 'v6-common-header',
    template: `
        <header class="v6-common-header">
            <span class="v6-common-header__hub">{{ hubName() }}</span>
            <span class="v6-common-header__user">{{ userName() }}</span>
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
            <span>{{ hostApp() }}</span>
            <span>Local build outside the BBH network</span>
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
