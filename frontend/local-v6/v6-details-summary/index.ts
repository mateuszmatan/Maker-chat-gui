import {Component, Input, NgModule} from '@angular/core';

export type V6DetailsSummaryValueType = string | number | null | undefined;

export interface V6DetailsSummaryFirstRow {
    label: string;
    value: V6DetailsSummaryValueType;
    additionalValue?: V6DetailsSummaryValueType;
    truncate?: boolean;
}

export interface V6DetailsSummarySecondRow {
    label: string;
    value: V6DetailsSummaryValueType;
    truncate?: boolean;
}

export interface V6DetailsSummaryData {
    firstRow: V6DetailsSummaryFirstRow[];
    secondRow: V6DetailsSummarySecondRow[];
}

@Component({
    selector: 'v6-details-summary',
    template: `
        <dl class="v6-details-summary__row v6-details-summary__row--first">
            @for (cell of data?.firstRow ?? []; track cell.label) {
                <div class="v6-details-summary__cell">
                    <dt>{{ cell.label }}</dt>
                    <dd [class.text-truncate]="cell.truncate" [attr.title]="cell.truncate ? cell.value : null">
                        {{ cell.value }}
                        @if (cell.additionalValue) {
                            <small>{{ cell.additionalValue }}</small>
                        }
                    </dd>
                </div>
            }
        </dl>
        @if (data?.secondRow?.length) {
            <dl class="v6-details-summary__row v6-details-summary__row--second">
                @for (cell of data?.secondRow ?? []; track cell.label) {
                    <div class="v6-details-summary__cell">
                        <dt>{{ cell.label }}</dt>
                        <dd [class.text-truncate]="cell.truncate" [attr.title]="cell.truncate ? cell.value : null">{{ cell.value }}</dd>
                    </div>
                }
            </dl>
        }
    `,
})
export class V6DetailsSummaryComponent {
    @Input() data?: V6DetailsSummaryData;
    @Input() dateTimePreferences?: unknown;
}

@NgModule({imports: [V6DetailsSummaryComponent], exports: [V6DetailsSummaryComponent]})
export class V6DetailsSummaryModule {
}
