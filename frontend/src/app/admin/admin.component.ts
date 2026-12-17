import {Component, signal} from '@angular/core';
import {V6NavigationModule} from '@v6/v6-navigation';
import {selectedTabIndex} from '../shared/format';
import {DomainsComponent} from './domains/domains.component';
import {MetricsComponent} from './metrics/metrics.component';
import {PromptsComponent} from './prompts/prompts.component';
import {ServicesComponent} from './services/services.component';

const SECTIONS = ['Prompts', 'Metrics', 'Services', 'Domains'];

@Component({
    selector: 'app-admin',
    imports: [V6NavigationModule, PromptsComponent, MetricsComponent, ServicesComponent, DomainsComponent],
    templateUrl: './admin.component.html',
})
export class AdminComponent {
    readonly tabs = SECTIONS.map(label => ({label, disabled: false, shouldFormatCounter: false}));
    readonly selectedSection = signal(0);

    selectSection(selection: unknown): void {
        this.selectedSection.set(selectedTabIndex(selection, SECTIONS, this.selectedSection()));
    }
}
