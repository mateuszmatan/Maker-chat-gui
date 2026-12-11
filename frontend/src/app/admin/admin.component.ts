import {Component, signal} from '@angular/core';
import {V6NavigationModule} from '@v6/v6-navigation';
import {selectedTabIndex} from '../shared/format';
import {MetricsComponent} from './metrics/metrics.component';
import {PromptsComponent} from './prompts/prompts.component';
import {UsersComponent} from './users/users.component';

const SECTIONS = ['Prompts', 'Users and roles', 'Metrics'];

@Component({
    selector: 'app-admin',
    imports: [V6NavigationModule, PromptsComponent, UsersComponent, MetricsComponent],
    templateUrl: './admin.component.html',
})
export class AdminComponent {
    readonly tabs = SECTIONS.map(label => ({label, disabled: false, shouldFormatCounter: false}));
    readonly selectedSection = signal(0);

    selectSection(selection: unknown): void {
        this.selectedSection.set(selectedTabIndex(selection, SECTIONS, this.selectedSection()));
    }
}
