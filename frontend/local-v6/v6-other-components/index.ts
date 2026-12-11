import {formatDate, NgTemplateOutlet} from '@angular/common';
import {
    Component,
    Directive,
    ElementRef,
    EventEmitter,
    HostListener,
    inject,
    Input,
    model,
    NgModule,
    Output,
    TemplateRef,
} from '@angular/core';
import {FormsModule} from '@angular/forms';

export interface V6SingleSelectListItem {
    id: number | string;
    title: string;
}

export interface MessageBoxItem {
    header: string;
    content: string;
    url: string;
}

export interface V6HistoryPanelListItem {
    date: string;
    description: string;
    id?: number | string;
}

const COLLAPSED_HISTORY_ITEMS = 3;

@Directive({
    selector: '[v6Tooltip]',
    exportAs: 'v6Tooltip',
    host: {'[attr.title]': 'v6TooltipDisabled ? null : v6Tooltip'},
})
export class V6TooltipDirective {
    @Input() v6Tooltip = '';
    @Input() v6TooltipDisabled = false;
}

@NgModule({imports: [V6TooltipDirective], exports: [V6TooltipDirective]})
export class V6TooltipModule {
}

@Component({
    selector: 'v6-loader',
    template: `
        <div class="v6-loader" [class.v6-loader--cover-parent]="coverParent">
            <span class="spinner-border" role="status" aria-label="Loading"></span>
        </div>
    `,
})
export class V6LoaderComponent {
    @Input() coverParent = false;
}

@Component({
    selector: 'v6-pop-over',
    imports: [NgTemplateOutlet],
    template: `
        <span class="v6-pop-over__trigger" (click)="toggle()">
            <ng-container [ngTemplateOutlet]="buttonTemplateRef"/>
        </span>
        @if (opened || !removeContentWhenClosed) {
            <div class="v6-pop-over__box v6-pop-over__box--{{ position }}"
                 [hidden]="!opened"
                 [style.overflow]="disableOverflow ? 'visible' : 'auto'">
                @if (header) {
                    <div class="v6-pop-over__header">
                        @if (headerTemplate; as template) {
                            <ng-container [ngTemplateOutlet]="template"/>
                        } @else {
                            {{ header }}
                        }
                    </div>
                }
                <ng-container [ngTemplateOutlet]="contentTemplateRef"/>
                @if (customFooter) {
                    <div class="v6-pop-over__footer">
                        <ng-container [ngTemplateOutlet]="customFooter"/>
                    </div>
                } @else if (showActions) {
                    <div class="v6-pop-over__footer">
                        <button type="button" class="btn btn-secondary btn-sm" (click)="cancel()">Cancel</button>
                        <button type="button" class="btn btn-primary btn-sm" [disabled]="applyDisabled" (click)="apply()">Apply</button>
                    </div>
                }
            </div>
        }
    `,
})
export class V6PopOverComponent {
    @Input() contentTemplateRef: TemplateRef<unknown> | null = null;
    @Input() buttonTemplateRef: TemplateRef<unknown> | null = null;
    @Input() customFooter?: TemplateRef<unknown>;
    @Input() header: string | TemplateRef<unknown> = '';
    @Input() position: 'right' | 'left' | 'middle' = 'left';
    @Input() disableOverflow = false;
    @Input() showActions = true;
    @Input() applyDisabled = false;
    @Input() removeContentWhenClosed = true;
    @Input() disabled = false;
    @Output() onCancel = new EventEmitter<void>();
    @Output() onApply = new EventEmitter<void>();

    opened = false;
    private readonly host: ElementRef<HTMLElement> = inject(ElementRef);

    get headerTemplate(): TemplateRef<unknown> | null {
        return this.header instanceof TemplateRef ? this.header : null;
    }

    toggle(): void {
        this.opened = !this.disabled && !this.opened;
    }

    close(): void {
        this.opened = false;
    }

    cancel(): void {
        this.close();
        this.onCancel.emit();
    }

    apply(): void {
        this.close();
        this.onApply.emit();
    }

    @HostListener('document:click', ['$event.target'])
    closeWhenClickedOutside(target: Node): void {
        if (this.opened && !this.host.nativeElement.contains(target)) {
            this.close();
        }
    }
}

@Component({
    selector: 'v6-single-select',
    imports: [FormsModule],
    template: `
        <input type="search" class="form-control form-control-sm" [placeholder]="searchPlaceholder" [(ngModel)]="searchText"/>
        <ul class="v6-single-select__list" role="listbox">
            @for (item of matchingItems; track item.id) {
                <li role="option" tabindex="0"
                    [class.v6-single-select__item--selected]="isSelected(item)"
                    [attr.aria-selected]="isSelected(item)"
                    (click)="selectedItem.set(item)"
                    (keydown.enter)="selectedItem.set(item)">
                    {{ item.title }}
                </li>
            }
        </ul>
    `,
})
export class V6SingleSelectComponent {
    @Input() items: V6SingleSelectListItem[] = [];
    @Input() searchPlaceholder = 'Search';
    selectedItem = model.required<V6SingleSelectListItem>();
    searchText = '';

    isSelected(item: V6SingleSelectListItem): boolean {
        const selected: V6SingleSelectListItem | undefined = this.selectedItem();
        return item.id === selected?.id;
    }

    get matchingItems(): V6SingleSelectListItem[] {
        const searched = this.searchText.trim().toLowerCase();
        return this.items.filter(item => item.title.toLowerCase().includes(searched));
    }
}

@Component({
    selector: 'v6-message-box',
    template: `
        @for (item of items; track $index) {
            <article class="v6-message-box__item">
                <h3 class="v6-message-box__header">{{ item.header }}</h3>
                <p class="v6-message-box__content">{{ item.content }}</p>
                <a class="v6-message-box__link" [href]="item.url">Read More</a>
            </article>
        }
    `,
})
export class V6MessageBoxComponent {
    @Input() items: MessageBoxItem[] = [];
}

@Component({
    selector: 'v6-history-panel-list',
    template: `
        <section class="v6-history-panel">
            <header class="v6-history-panel__header">{{ headerText }}</header>
            <ol class="v6-history-panel__timeline"
                [class.v6-history-panel__timeline--completed]="completed"
                [style.max-height.px]="expanded ? timelineMaxHeightAfterExpand : timelineHeight">
                @for (item of items; track item.id ?? $index) {
                    <li>
                        <time>{{ item.date }}</time>
                        <span>{{ item.description }}</span>
                    </li>
                }
            </ol>
            @if (items.length > collapsedItems) {
                <button type="button" class="btn btn-link btn-sm" (click)="expanded = !expanded">
                    {{ expanded ? hideButtonText : showButtonText }}
                </button>
            }
        </section>
    `,
})
export class V6HistoryPanelListComponent {
    @Input() items: V6HistoryPanelListItem[] = [];
    @Input() completed = false;
    @Input() headerText = 'History';
    @Input() showButtonText = 'Show';
    @Input() hideButtonText = 'Hide';
    @Input() timelineHeight = 170;
    @Input() timelineMaxHeightAfterExpand = 500;

    expanded = false;
    readonly collapsedItems = COLLAPSED_HISTORY_ITEMS;
}

@Component({
    selector: 'v6-calendar',
    template: `
        <input type="date" class="form-control"
               [attr.placeholder]="placeholder"
               [value]="isoDate"
               (change)="select($any($event.target).value)"/>
    `,
})
export class V6CalendarComponent {
    @Input() placeholder = 'yyyy-mm-dd';
    @Input() autoClose = false;
    model = model.required<Date>();

    get isoDate(): string {
        return formatDate(this.model(), 'yyyy-MM-dd', 'en-US');
    }

    select(isoDate: string): void {
        if (isoDate) {
            this.model.set(new Date(`${isoDate}T00:00:00`));
        }
    }
}

const COMPONENTS = [
    V6LoaderComponent,
    V6PopOverComponent,
    V6SingleSelectComponent,
    V6MessageBoxComponent,
    V6HistoryPanelListComponent,
    V6CalendarComponent,
];

@NgModule({imports: COMPONENTS, exports: COMPONENTS})
export class V6OtherComponentsModule {
}
