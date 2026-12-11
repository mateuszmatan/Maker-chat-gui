import {Component, computed, input} from '@angular/core';
import {Bucket} from '../../model/admin-model';
import {DurationPipe} from '../../pipes/duration-pipe';
import {formatPercent} from '../../shared/format';

const FULL_WIDTH_PERCENT = 100;

@Component({
    selector: 'app-bucket-table',
    imports: [DurationPipe],
    templateUrl: './bucket-table.component.html',
    styleUrl: './bucket-table.component.css',
})
export class BucketTableComponent {
    readonly title = input.required<string>();
    readonly keyLabel = input.required<string>();
    readonly buckets = input.required<Bucket[]>();
    readonly keyNames = input<Partial<Record<string, string>>>({});

    private readonly mostPrompts = computed(() => Math.max(1, ...this.buckets().map(bucket => bucket.prompts)));
    readonly percent = formatPercent;

    shareOfBusiest(bucket: Bucket): number {
        return bucket.prompts * FULL_WIDTH_PERCENT / this.mostPrompts();
    }
}
