import {Component, EventEmitter, Input, NgModule, Output} from '@angular/core';
import {RouterLink, RouterLinkActive} from '@angular/router';

export interface V6Page {
    link: string;
    title: string;
    routerLinkActive?: string;
    disabled?: boolean;
    externalLinkTarget?: '_blank' | '_self' | '_parent' | '_top';
    count?: string;
    tooltip?: string;
    queryParams?: Record<string, unknown>;
}

export interface V6TableTabConfig {
    label: string;
    badgeCounter?: number;
    disabled?: boolean;
    tooltip?: string;
    shouldFormatCounter?: boolean;
}

@Component({
    selector: 'v6-navigation',
    imports: [RouterLink, RouterLinkActive],
    template: `
        <nav class="v6-navigation" [class.v6-navigation--secondary]="isSecondary" [class.v6-navigation--tertiary]="isTetriary">
            @for (page of pages ?? []; track page.link) {
                <a class="v6-navigation__link"
                   [routerLink]="page.link"
                   [queryParams]="page.queryParams"
                   [routerLinkActive]="page.routerLinkActive ?? 'active'"
                   [class.v6-navigation__link--disabled]="page.disabled"
                   [attr.title]="page.tooltip">
                    {{ page.title }}
                    @if (page.count) {
                        <span class="badge text-bg-light">{{ page.count }}</span>
                    }
                </a>
            }
        </nav>
    `,
})
export class V6NavigationComponent {
    @Input() pages?: V6Page[];
    @Input() isSecondary = false;
    @Input() isTetriary = false;
    @Input() autoDetectRoutes = false;
}

@Component({
    selector: 'v6-table-tabs',
    template: `
        <ul class="nav nav-tabs v6-table-tabs" role="tablist">
            @for (tab of tabsConfig; track tab.label; let index = $index) {
                <li class="nav-item" role="presentation">
                    <button type="button" role="tab" class="nav-link"
                            [class.active]="index === selectedTabIndex"
                            [attr.aria-selected]="index === selectedTabIndex"
                            [attr.title]="tab.tooltip"
                            [disabled]="tab.disabled"
                            (click)="select(index)">
                        {{ tab.label }}
                        @if (tab.badgeCounter !== undefined) {
                            <span class="badge text-bg-secondary">{{ tab.badgeCounter }}</span>
                        }
                    </button>
                </li>
            }
        </ul>
    `,
})
export class V6TableTabsComponent {
    @Input() tabsConfig: V6TableTabConfig[] = [];
    @Input() selectedTabIndex = 0;
    @Output() selectionChanged = new EventEmitter<number>();

    select(index: number): void {
        if (index !== this.selectedTabIndex) {
            this.selectedTabIndex = index;
            this.selectionChanged.emit(index);
        }
    }
}

@NgModule({
    imports: [V6NavigationComponent, V6TableTabsComponent],
    exports: [V6NavigationComponent, V6TableTabsComponent],
})
export class V6NavigationModule {
}
