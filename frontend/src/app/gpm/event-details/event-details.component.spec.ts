import {HttpErrorResponse} from '@angular/common/http';
import {NO_ERRORS_SCHEMA} from '@angular/core';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {of, throwError} from 'rxjs';
import {EventDetails, Stage} from '../../model/admin-model';
import {DurationPipe} from '../../pipes/duration-pipe';
import {GpmApiService} from '../../services/gpm-api.service';
import {ModalComponent} from '../../shared/modal/modal.component';
import {EventDetailsComponent} from './event-details.component';

describe('EventDetailsComponent', () => {
    let fixture: ComponentFixture<EventDetailsComponent>;
    let component: EventDetailsComponent;
    let page: HTMLElement;
    let api: jasmine.SpyObj<GpmApiService>;

    const gui: Stage = {
        key: 'gui', name: 'AIden GUI', status: 'SUCCESS', startedAt: '2026-12-11T14:49:50', durationMs: 6, error: null,
        details: {metadata: {eventId: 72, requestId: 'req-72', lanId: 'A100001', promptVersion: 2, sessionId: null}, prompt: 'Volume by settlement desk'},
    };
    const ai: Stage = {
        key: 'ai', name: 'AI Lab', status: 'SUCCESS', startedAt: '2026-12-11T14:49:50', durationMs: 15, error: null,
        details: {sql: 'SELECT settlement_desk FROM fx_trades'},
    };
    const succeededData: Stage = {
        key: 'backend', name: 'KDB', status: 'SUCCESS', startedAt: '2026-12-11T14:49:50', durationMs: 27, error: null,
        details: {
            sql: 'SELECT currency_pair FROM fx_trades', executedKdbSql: 'select currency_pair from fx_trades',
            columns: ['currency_pair', 'trades'], rows: [['EUR/USD', '412'], ['USD/JPY', '301']], totalRows: 2,
            serviceDurationMs: '85', traceId: 'req-71',
        },
    };
    const failedData: Stage = {
        key: 'backend', name: 'KDB', status: 'FAILED', startedAt: '2026-12-11T14:49:50', durationMs: 22,
        error: 'kdb error: settlement_desk (unknown column)', details: {sql: 'SELECT settlement_desk FROM fx_trades'},
    };
    const details = (stages: Stage[], failed: boolean): EventDetails => ({
        event: {
            eventId: 72, lanId: 'A100001', requestTimestamp: '2026-12-11T14:49:50', promptStart: 'Volume by settlement desk',
            domainId: 2, failed, durationMs: 46,
        },
        stages,
    });

    const open = (loaded: EventDetails): void => {
        api.details.and.returnValue(of(loaded));
        fixture.componentRef.setInput('eventId', 72);
        fixture.detectChanges();
        fixture.detectChanges();
        page = fixture.nativeElement;
    };
    const stageCards = (): HTMLElement[] => Array.from(page.querySelectorAll<HTMLElement>('.pipeline__stage'));

    beforeEach(() => {
        api = jasmine.createSpyObj<GpmApiService>('GpmApiService', ['details']);
        TestBed.configureTestingModule({providers: [{provide: GpmApiService, useValue: api}]})
            .overrideComponent(EventDetailsComponent, {set: {imports: [ModalComponent, DurationPipe], schemas: [NO_ERRORS_SCHEMA]}});
        fixture = TestBed.createComponent(EventDetailsComponent);
        component = fixture.componentInstance;
    });

    it('shows the three stages as a pipeline with result and time spent', () => {
        open(details([gui, ai, failedData], true));

        expect(api.details).toHaveBeenCalledOnceWith(72);
        expect(stageCards().map(card => card.querySelector('.pipeline__name')?.textContent)).toEqual(['AIden GUI', 'AI Lab', 'KDB']);
        expect(stageCards().map(card => card.querySelector('.app-status')?.textContent)).toEqual(['Success', 'Success', 'Failed']);
        expect(stageCards().map(card => card.querySelector('.pipeline__time')?.textContent)).toEqual(['6 ms', '15 ms', '22 ms']);
    });

    it('selects the failing stage first and shows its error before the SQL', () => {
        open(details([gui, ai, failedData], true));

        expect(component.highlightedStage()?.key).toBe('backend');
        expect(page.querySelector('.stage__error')?.textContent).toContain('kdb error: settlement_desk (unknown column)');
        expect(page.querySelector('.stage__code')?.textContent).toBe('SELECT settlement_desk FROM fx_trades');
    });

    it('shows metadata and the prompt when the pointer is over the GUI stage', () => {
        open(details([gui, ai, failedData], true));

        stageCards()[0].dispatchEvent(new Event('mouseenter'));
        fixture.detectChanges();

        expect(component.highlightedStage()?.key).toBe('gui');
        expect(page.querySelector('.stage__code')?.textContent).toBe('Volume by settlement desk');
        expect(page.querySelector('.stage__metadata')?.textContent).toContain('req-72');
        expect(page.querySelector('.stage__metadata')?.textContent).toContain('–');
    });

    it('shows the generated SQL when the AI Lab stage gets the focus', () => {
        open(details([gui, ai, failedData], true));

        stageCards()[1].dispatchEvent(new Event('focus'));
        fixture.detectChanges();

        expect(page.querySelector('.stage__label')?.textContent).toContain('Generated SQL');
        expect(page.querySelector('.stage__code')?.textContent).toBe('SELECT settlement_desk FROM fx_trades');
    });

    it('shows the data response table of a successful request', () => {
        open(details([gui, ai, succeededData], false));

        expect(component.highlightedStage()?.key).toBe('backend');
        expect(page.querySelector('.stage__error')).toBeNull();
        expect(Array.from(page.querySelectorAll('.stage__data th')).map(cell => cell.textContent)).toEqual(['currency_pair', 'trades']);
        expect(page.querySelectorAll('.stage__data tbody tr').length).toBe(2);
        expect(page.querySelector('.stage')?.textContent).toContain('2 of 2 rows');
        expect(page.querySelector('.stage')?.textContent).toContain('select currency_pair from fx_trades');
    });

    it('explains a rejection by AI Lab and a stage that was not reached', () => {
        const rejected: Stage = {...ai, status: 'REJECTED', error: 'REJECT: I cannot modify data.', details: {sql: 'REJECT_AT_LLM_NO_DATA_MUTATION'}};
        const skipped: Stage = {key: 'backend', name: 'KDB', status: 'SKIPPED', startedAt: null, durationMs: null, error: null, details: {}};
        open(details([gui, rejected, skipped], true));

        expect(component.highlightedStage()?.key).toBe('ai');
        expect(page.querySelector('.stage__label')?.textContent).toContain('Response of AI Lab');
        expect(stageCards()[2].querySelector('.app-status')?.textContent).toBe('Not reached');

        stageCards()[2].click();
        fixture.detectChanges();
        expect(page.querySelector('.stage')?.textContent).toContain('The request stopped before this stage.');
    });

    it('summarises who asked what, when, with which result and prompt version', () => {
        open(details([gui, ai, failedData], true));
        const summary = component.summary();

        expect(summary?.firstRow.map(cell => cell.value)).toEqual(['A100001', '12/11/2026 14:49:50', 'Failed', '46 ms']);
        expect(summary?.secondRow.map(cell => cell.value)).toEqual(['Volume by settlement desk', '2', '2', 'req-72']);
    });

    it('shows the reason when the event cannot be loaded', () => {
        api.details.and.returnValue(throwError(() => new HttpErrorResponse({status: 404, error: {detail: 'Event 72 not found'}})));
        fixture.componentRef.setInput('eventId', 72);
        fixture.detectChanges();
        fixture.detectChanges();

        expect(fixture.nativeElement.querySelector('.alert')?.textContent).toBe('Event 72 not found');
    });

    it('tells the page to close the dialog', () => {
        const closed = jasmine.createSpy('closed');
        component.closed.subscribe(closed);
        open(details([gui, ai, failedData], true));

        Array.from(page.querySelectorAll('button')).find(button => button.textContent?.trim() === 'Close')?.click();

        expect(closed).toHaveBeenCalled();
    });
});
