import {Pipe, PipeTransform} from '@angular/core';
import {formatDuration} from '../shared/format';

@Pipe({name: 'duration'})
export class DurationPipe implements PipeTransform {
    transform(millis: number | null | undefined): string {
        return formatDuration(millis);
    }
}
