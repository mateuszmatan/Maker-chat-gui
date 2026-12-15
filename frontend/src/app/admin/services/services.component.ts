import {Component, computed, inject, OnInit, signal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {V6OtherComponentsModule} from '@v6/v6-other-components';
import {interval} from 'rxjs';
import {ServiceStatus} from '../../model/admin-model';
import {BbhDatePipe} from '../../pipes/bbh-date-pipe';
import {DurationPipe} from '../../pipes/duration-pipe';
import {AdminApiService} from '../../services/admin-api.service';
import {apiErrorDetail} from '../../shared/format';

export const REFRESH_INTERVAL_MS = 30_000;

@Component({
    selector: 'app-services',
    imports: [V6OtherComponentsModule, BbhDatePipe, DurationPipe],
    templateUrl: './services.component.html',
    styleUrl: './services.component.css',
})
export class ServicesComponent implements OnInit {
    private readonly api = inject(AdminApiService);

    readonly services = signal<ServiceStatus[]>([]);
    readonly loading = signal(false);
    readonly readFailure = signal<string | undefined>(undefined);

    readonly notResponding = computed(() => this.services().filter(service => !service.up).length);
    readonly checkedAt = computed(() => this.services()[0]?.checkedAt);
    readonly summary = computed(() => {
        const total = this.services().length;
        const notResponding = this.notResponding();
        if (notResponding === 0) {
            return `All ${total} services are up and running.`;
        }
        return `${notResponding} of ${total} services ${notResponding === 1 ? 'is' : 'are'} not responding.`;
    });

    constructor() {
        interval(REFRESH_INTERVAL_MS).pipe(takeUntilDestroyed()).subscribe(() => this.refresh());
    }

    ngOnInit(): void {
        this.refresh();
    }

    refresh(): void {
        this.loading.set(true);
        this.api.services().subscribe({
            next: services => {
                this.services.set(services);
                this.readFailure.set(undefined);
                this.loading.set(false);
            },
            error: failure => {
                this.readFailure.set(apiErrorDetail(failure, 'The status of the services could not be read.'));
                this.loading.set(false);
            },
        });
    }
}
