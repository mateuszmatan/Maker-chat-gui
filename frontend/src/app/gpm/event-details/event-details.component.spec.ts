import {HttpErrorResponse} from '@angular/common/http';
import {NO_ERRORS_SCHEMA} from '@angular/core';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {By} from '@angular/platform-browser';
import {of, throwError} from 'rxjs';
import {EventDetails, Hop, Participant, Stage, StageKey} from '../../model/admin-model';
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
        key: 'ai', name: 'AI Lab', status: 'SUCCESS', startedAt: '2026-12-11T14:49:50.006', durationMs: 15, error: null,
        details: {sql: 'SELECT settlement_desk FROM fx_trades'},
    };
    const succeededData: Stage = {
        key: 'backend', name: 'KDB', status: 'SUCCESS', startedAt: '2026-12-11T14:49:50.021', durationMs: 27, error: null,
        details: {
            sql: 'SELECT currency_pair FROM fx_trades', executedKdbSql: 'select currency_pair from fx_trades',
            columns: ['currency_pair', 'trades'], rows: [['EUR/USD', '412'], ['USD/JPY', '301']], totalRows: 2,
            serviceDurationMs: 21, connectionMs: 4, traceId: 'req-71',
        },
    };
    const failedData: Stage = {
        key: 'backend', name: 'KDB', status: 'FAILED', startedAt: null, durationMs: 22,
        error: 'kdb error: settlement_desk (unknown column)', details: {sql: 'SELECT settlement_desk FROM fx_trades'},
    };
    const participants: Participant[] = [
        {key: 'user', name: 'Business user', role: null},
        {key: 'server', name: 'AIden GUI', role: 'server'},
        {key: 'aiProxy', name: 'AI Lab Proxy', role: null},
        {key: 'dataService', name: 'KDB', role: 'data service'},
        {key: 'database', name: 'KDB', role: 'database'},
    ];
    const hop = (step: number, stage: StageKey, from: string, to: string, label: string, rest: Partial<Hop> = {}): Hop => ({
        step, stage, from, to, label, status: 'SUCCESS', at: null, durationMs: null, timedFromStep: null,
        reported: false, note: null, error: null, details: {}, ...rest,
    });
    const path: Hop[] = [
        hop(1, 'gui', 'user', 'server', 'Sends the question', {note: 'Not measured. The audit clock starts later.', details: {prompt: 'Volume by settlement desk'}}),
        hop(2, 'gui', 'server', 'server', 'Registers the event', {at: '2026-12-11T14:49:50', durationMs: 6, timedFromStep: 2}),
        hop(3, 'ai', 'server', 'aiProxy', 'Sends the prompt', {at: '2026-12-11T14:49:50.006'}),
        hop(4, 'ai', 'aiProxy', 'server', 'Returns the SQL', {
            at: '2026-12-11T14:49:50.021', durationMs: 15, timedFromStep: 3, details: {sql: 'SELECT settlement_desk FROM fx_trades'},
        }),
        hop(5, 'backend', 'server', 'dataService', 'Sends the SQL', {details: {sql: 'SELECT settlement_desk FROM fx_trades', traceId: 'req-72'}}),
        hop(6, 'backend', 'dataService', 'database', 'Runs the statement', {status: 'UNKNOWN', note: 'Not visible from the GUI server.'}),
        hop(7, 'backend', 'database', 'dataService', 'Returns the rows', {durationMs: 21, timedFromStep: 6, reported: true}),
        hop(8, 'backend', 'dataService', 'server', 'Returns the data table', {
            status: 'FAILED', durationMs: 22, timedFromStep: 5, error: 'kdb error: settlement_desk (unknown column)',
        }),
        hop(9, 'gui', 'server', 'user', 'Shows the message', {details: {answer: 'kdb error: settlement_desk (unknown column)'}}),
        hop(10, 'backend', 'server', 'dataService', 'Retries the SQL', {status: 'SKIPPED'}),
    ];
    const details = (stages: Stage[], failed: boolean): EventDetails => ({
        event: {
            eventId: 72, lanId: 'A100001', requestTimestamp: '2026-12-11T14:49:50', promptStart: 'Volume by settlement desk',
            domainId: 2, failed, durationMs: 46, failure: failed ? 'Error occurred during execution in KDB' : null,
        },
        stages, participants, path,
    });

    const open = (loaded: EventDetails): void => {
        api.details.and.returnValue(of(loaded));
        fixture.componentRef.setInput('eventId', 72);
        fixture.detectChanges();
        fixture.detectChanges();
        page = fixture.nativeElement;
    };
    const stageCards = (): HTMLElement[] => Array.from(page.querySelectorAll<HTMLElement>('.pipeline__stage'));
    const pointAtStep = (step: number): void => {
        fixture.debugElement.query(By.css('app-event-path')).triggerEventHandler('stepSelected', path[step - 1]);
        fixture.detectChanges();
    };
    const facts = (): Record<string, string> => Object.fromEntries(Array.from(page.querySelectorAll('.stage__facts div'))
        .map(fact => [fact.querySelector('dt')?.textContent ?? '', fact.querySelector('dd')?.textContent ?? '']));
    const labels = (): string[] => Array.from(page.querySelectorAll('.stage__label')).map(label => label.firstChild?.textContent?.trim() ?? '');

    beforeEach(() => {
        api = jasmine.createSpyObj<GpmApiService>('GpmApiService', ['details']);
        TestBed.configureTestingModule({providers: [{provide: GpmApiService, useValue: api}]})
            .overrideComponent(EventDetailsComponent, {set: {imports: [ModalComponent, DurationPipe], schemas: [NO_ERRORS_SCHEMA]}});
        fixture = TestBed.createComponent(EventDetailsComponent);
        component = fixture.componentInstance;
    });

    it('shows the stages as a pipeline with result and time spent', () => {
        open(details([gui, ai, failedData], true));

        expect(api.details).toHaveBeenCalledOnceWith(72);
        expect(stageCards().map(card => card.querySelector('.pipeline__name')?.textContent)).toEqual(['AIden GUI', 'AI Lab', 'KDB']);
        expect(stageCards().map(card => card.querySelector('.app-status')?.textContent)).toEqual(['Success', 'Success', 'Failed']);
        expect(stageCards().map(card => card.querySelector('.pipeline__time')?.textContent)).toEqual(['6 ms', '15 ms', '22 ms']);
    });

    it('selects the failing stage first and shows its error before the SQL', () => {
        open(details([gui, ai, failedData], true));

        expect(component.highlightedStage()?.key).toBe('backend');
        expect(page.querySelector('.stage__header .app-section-title')?.textContent).toBe('KDB');
        expect(page.querySelector('.stage__header .app-status')?.textContent).toBe('Failed');
        expect(page.querySelector('.stage__error')?.textContent).toContain('kdb error: settlement_desk (unknown column)');
        expect(page.querySelector('.stage__code')?.textContent).toBe('SELECT settlement_desk FROM fx_trades');
        expect(facts()).toEqual({Time: '22 ms'});
    });

    it('shows the prompt and metadata when the pointer is over the GUI stage', () => {
        open(details([gui, ai, failedData], true));

        stageCards()[0].dispatchEvent(new Event('mouseenter'));
        fixture.detectChanges();

        expect(component.highlightedStage()?.key).toBe('gui');
        expect(labels()).toEqual(['Prompt', 'Metadata']);
        expect(page.querySelector('.stage__code')?.textContent).toBe('Volume by settlement desk');
        expect(page.querySelector('.stage__metadata')?.textContent).toContain('req-72');
        expect(page.querySelector('.stage__metadata')?.textContent).toContain('–');
        expect(facts()).toEqual({'Started at': '14:49:50.000', Time: '6 ms'});
    });

    it('shows the generated SQL when the AI Lab stage gets the focus', () => {
        open(details([gui, ai, failedData], true));

        stageCards()[1].dispatchEvent(new Event('focus'));
        fixture.detectChanges();

        expect(labels()).toEqual(['Generated SQL']);
        expect(page.querySelector('.stage__code')?.textContent).toBe('SELECT settlement_desk FROM fx_trades');
        expect(facts()['Started at']).toBe('14:49:50.006');
    });

    it('shows the data response table of a successful request with the time in the service and on the connection', () => {
        open(details([gui, ai, succeededData], false));

        expect(component.highlightedStage()?.key).toBe('backend');
        expect(page.querySelector('.stage__error')).toBeNull();
        expect(labels()).toEqual(['Executed query', 'Statement run by the data service', 'Data response']);
        expect(Array.from(page.querySelectorAll('.stage__data th')).map(cell => cell.textContent)).toEqual(['currency_pair', 'trades']);
        expect(page.querySelectorAll('.stage__data tbody tr').length).toBe(2);
        expect(page.querySelector('.stage')?.textContent).toContain('2 of 2 rows');
        expect(page.querySelector('.stage')?.textContent).toContain('21 ms in the data service');
        expect(page.querySelector('.stage')?.textContent).toContain('4 ms on the connection');
        expect(page.querySelector('.stage')?.textContent).toContain('select currency_pair from fx_trades');
        expect(facts()['Trace ID']).toBe('req-71');
    });

    it('explains a rejection by AI Lab and a stage that was not reached', () => {
        const rejected: Stage = {...ai, status: 'REJECTED', error: 'REJECT: I cannot modify data.', details: {answer: 'REJECT_AT_LLM_NO_DATA_MUTATION'}};
        const skipped: Stage = {key: 'backend', name: 'KDB', status: 'SKIPPED', startedAt: null, durationMs: null, error: null, details: {}};
        open(details([gui, rejected, skipped], true));

        expect(component.highlightedStage()?.key).toBe('ai');
        expect(labels()).toEqual(['Answer of AI Lab']);
        expect(stageCards()[2].querySelector('.app-status')?.textContent).toBe('Not reached');

        stageCards()[2].click();
        fixture.detectChanges();
        expect(page.querySelector('.stage')?.textContent).toContain('The request stopped before this stage.');
        expect(facts()).toEqual({Time: 'Not measured'});
    });

    it('hands the participants, the path and the selection to the communication path', () => {
        open(details([gui, ai, failedData], true));
        const pathView = fixture.debugElement.query(By.css('app-event-path'));

        expect(pathView.properties['participants']).toBe(participants);
        expect(pathView.properties['path']).toBe(path);
        expect(pathView.properties['selectedStage']).toBe('backend');
        expect(pathView.properties['selectedStep']).toBeUndefined();

        pointAtStep(4);
        expect(pathView.properties['selectedStage']).toBe('ai');
        expect(pathView.properties['selectedStep']).toBe(4);
        expect(stageCards()[1].classList).toContain('pipeline__stage--highlighted');
        expect(stageCards()[1].getAttribute('aria-pressed')).toBe('false');
    });

    it('shows what a step carried, when it arrived and how long the round trip took', () => {
        open(details([gui, ai, failedData], true));

        pointAtStep(4);

        expect(page.querySelector('.stage__header .app-section-title')?.textContent).toBe('Step 4 · AI Lab Proxy → AIden GUI server');
        expect(page.querySelector('.stage__caption')?.textContent).toBe('Returns the SQL');
        expect(facts()).toEqual({At: '14:49:50.021', Time: '15 ms, measured by the GUI server from step 3 to this step'});
        expect(labels()).toEqual(['Generated SQL']);
    });

    it('times work inside one participant on its own and names a time reported by the data service', () => {
        open(details([gui, ai, failedData], true));

        pointAtStep(2);
        expect(page.querySelector('.stage__header .app-section-title')?.textContent).toBe('Step 2 · AIden GUI server');
        expect(facts()).toEqual({'Started at': '14:49:50.000', Time: '6 ms, measured by the GUI server'});

        pointAtStep(7);
        expect(facts()['Time']).toBe('21 ms, reported by the data service from step 6 to this step');
    });

    it('explains a step without a time of its own through the span that contains it', () => {
        open(details([gui, ai, failedData], true));

        pointAtStep(5);
        expect(facts()).toEqual({Time: 'Part of the 22 ms measured by the GUI server at step 8', 'Trace ID': 'req-72'});
        expect(labels()).toEqual(['Executed query']);

        pointAtStep(6);
        expect(facts()['Time']).toBe('Part of the 21 ms reported by the data service at step 7');
        expect(page.querySelector('.stage__note')?.textContent).toBe('Not visible from the GUI server.');
        expect(page.querySelector('.stage__header .app-status')?.textContent).toBe('Not known');

        pointAtStep(1);
        expect(facts()['Time']).toBe('Not measured');
        expect(page.querySelector('.stage__note')?.textContent).toBe('Not measured. The audit clock starts later.');
    });

    it('shows the error of a failed step, the message the user saw and a step that was not reached', () => {
        open(details([gui, ai, failedData], true));

        pointAtStep(8);
        expect(page.querySelector('.stage__error')?.textContent).toContain('Failed: kdb error: settlement_desk (unknown column)');

        pointAtStep(9);
        expect(labels()).toEqual(['Message shown to the user']);

        pointAtStep(10);
        expect(page.querySelector('.stage')?.textContent).toContain('The request stopped before this step.');
        expect(facts()).toEqual({});
    });

    it('returns from a step to the whole stage when the pointer goes back to a stage card', () => {
        open(details([gui, ai, failedData], true));
        pointAtStep(4);

        stageCards()[0].dispatchEvent(new Event('mouseenter'));
        fixture.detectChanges();

        expect(component.highlightedStep()).toBeUndefined();
        expect(page.querySelector('.stage__header .app-section-title')?.textContent).toBe('AIden GUI');
    });

    it('shows a response that could not be read as a table as raw text', () => {
        open(details([gui, ai, {...succeededData, details: {raw: '{broken'}}], false));

        expect(labels()).toEqual(['Raw response']);
        expect(page.querySelector('.stage__code')?.textContent).toBe('{broken');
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
