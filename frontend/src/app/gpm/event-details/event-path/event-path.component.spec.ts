import {ComponentFixture, TestBed} from '@angular/core/testing';
import {Hop, Participant, StageKey, StepStatus} from '../../../model/admin-model';
import {EventPathComponent} from './event-path.component';

describe('EventPathComponent', () => {
    let fixture: ComponentFixture<EventPathComponent>;
    let page: HTMLElement;

    const participants: Participant[] = [
        {key: 'user', name: 'Business user', role: null},
        {key: 'server', name: 'AIden GUI', role: 'server'},
        {key: 'aiProxy', name: 'AI Lab Proxy', role: null},
        {key: 'dataService', name: 'KDB', role: 'data service'},
        {key: 'database', name: 'KDB', role: 'database'},
    ];
    const hop = (step: number, stage: StageKey, from: string, to: string, label: string, timing: Partial<Hop> = {}): Hop => ({
        step, stage, from, to, label, status: 'SUCCESS' as StepStatus, at: null, durationMs: null, timedFromStep: null,
        reported: false, note: null, error: null, details: {}, ...timing,
    });
    const path: Hop[] = [
        hop(1, 'gui', 'user', 'server', 'Sends the question'),
        hop(2, 'gui', 'server', 'server', 'Registers the event', {durationMs: 54, timedFromStep: 2}),
        hop(3, 'ai', 'server', 'aiProxy', 'Sends the prompt'),
        hop(4, 'ai', 'aiProxy', 'server', 'Returns the SQL', {durationMs: 1668, timedFromStep: 3}),
        hop(5, 'backend', 'server', 'dataService', 'Sends the SQL'),
        hop(6, 'backend', 'dataService', 'database', 'Runs the statement', {status: 'UNKNOWN'}),
        hop(7, 'backend', 'database', 'dataService', 'Returns the rows', {durationMs: 367, timedFromStep: 6, reported: true}),
        hop(8, 'backend', 'dataService', 'server', 'Returns the data table', {status: 'FAILED', durationMs: 394, timedFromStep: 5}),
        hop(9, 'gui', 'server', 'user', 'Shows the message', {status: 'SKIPPED'}),
    ];

    const rows = (): HTMLElement[] => Array.from(page.querySelectorAll<HTMLElement>('.path__hops .path__row'));
    const texts = (selector: string): string[] =>
        rows().map(row => row.querySelector(selector)?.textContent?.trim() ?? '');
    const render = (inputs: Record<string, unknown> = {}): void => {
        fixture.componentRef.setInput('participants', participants);
        fixture.componentRef.setInput('path', path);
        Object.entries(inputs).forEach(([name, value]) => fixture.componentRef.setInput(name, value));
        fixture.detectChanges();
        page = fixture.nativeElement;
    };

    beforeEach(() => {
        fixture = TestBed.createComponent(EventPathComponent);
    });

    it('draws one lane per participant and one row per step', () => {
        render();

        expect(Array.from(page.querySelectorAll('.path__participant strong')).map(name => name.textContent))
            .toEqual(['Business user', 'AIden GUI', 'AI Lab Proxy', 'KDB', 'KDB']);
        expect(Array.from(page.querySelectorAll('.path__participant span')).map(role => role.textContent))
            .toEqual(['server', 'data service', 'database']);
        expect(page.querySelector<HTMLElement>('.path')?.style.getPropertyValue('--lanes')).toBe('5');
        expect(texts('.path__step')).toEqual(['1', '2', '3', '4', '5', '6', '7', '8', '9']);
        expect(texts('.path__action')[3]).toBe('Returns the SQL');
    });

    it('points every arrow from the sender to the receiver and marks work inside one participant', () => {
        render();
        const arrows = rows().map(row => row.querySelector<HTMLElement>('.path__arrow')!);

        expect(arrows.map(arrow => arrow.style.gridColumn)).toEqual(
            ['2 / 4', '3 / 5', '4 / 6', '4 / 6', '4 / 8', '8 / 10', '8 / 10', '4 / 8', '2 / 4']);
        expect(arrows.map(arrow => arrow.classList.contains('path__arrow--back')))
            .toEqual([false, false, false, true, false, false, true, true, true]);
        expect(arrows.map(arrow => arrow.classList.contains('path__arrow--self')))
            .toEqual([false, true, false, false, false, false, false, false, false]);
        expect(texts('.path__route').slice(0, 3)).toEqual(
            ['Business user → AIden GUI server', 'AIden GUI server', 'AIden GUI server → AI Lab Proxy']);
    });

    it('brackets every span measured by the GUI server and shows its time on the closing step', () => {
        render();
        const partOf = (row: HTMLElement): string => ['start', 'middle', 'end', 'single']
            .find(part => row.querySelector('.path__time')?.classList.contains(`path__time--${part}`)) ?? '';

        expect(rows().map(partOf)).toEqual(['', 'single', 'start', 'end', 'start', 'middle', 'middle', 'end', '']);
        expect(texts('.path__time')).toEqual(['', '54 ms', '', '1.67 s', '', '', '', '394 ms', '']);
    });

    it('shows a time reported by the called service next to the step instead of a bracket', () => {
        render();

        expect(texts('.path__reported')[6]).toBe('367 ms reported by the service');
        expect(texts('.path__reported').filter(text => text).length).toBe(1);
    });

    it('marks steps that failed, were not reached or are not visible, and names the outcome', () => {
        render();

        expect(rows()[5].classList).toContain('path__row--unknown');
        expect(rows()[7].classList).toContain('path__row--failed');
        expect(rows()[8].classList).toContain('path__row--skipped');
        expect(texts('.path__outcome')).toEqual(['', '', '', '', '', 'Not known', '', 'Failed', 'Not reached']);
        expect(rows()[7].getAttribute('aria-label'))
            .toBe('Step 8. KDB data service → AIden GUI server. Returns the data table. Failed. 394 ms');
        expect(rows()[6].getAttribute('aria-label'))
            .toBe('Step 7. KDB database → KDB data service. Returns the rows. Success. 367 ms');
    });

    it('marks a rejected step', () => {
        fixture.componentRef.setInput('participants', participants);
        fixture.componentRef.setInput('path', [hop(1, 'ai', 'aiProxy', 'server', 'Returns the SQL', {status: 'REJECTED'})]);
        fixture.detectChanges();

        expect(fixture.nativeElement.querySelector('.path__hops .path__row').classList).toContain('path__row--rejected');
    });

    it('tells the dialog which step the pointer, the focus or a click is on', () => {
        const selected: number[] = [];
        fixture.componentInstance.stepSelected.subscribe(step => selected.push(step.step));
        render();

        rows()[3].dispatchEvent(new Event('mouseenter'));
        rows()[4].dispatchEvent(new Event('focus'));
        rows()[7].click();

        expect(selected).toEqual([4, 5, 8]);
    });

    it('highlights the selected step, the steps timed together with it and the two participants involved', () => {
        render({selectedStep: 6, selectedStage: 'backend'});
        const marked = (modifier: string): number[] => rows()
            .filter(row => row.classList.contains(`path__row--${modifier}`)).map(row => Number(row.querySelector('.path__step')?.textContent));

        expect(marked('selected')).toEqual([6]);
        expect(marked('timed')).toEqual([5, 6, 7, 8]);
        expect(marked('in-stage')).toEqual([]);
        expect(rows()[5].getAttribute('aria-pressed')).toBe('true');
        expect(Array.from(page.querySelectorAll('.path__participant--active span')).map(role => role.textContent))
            .toEqual(['data service', 'database']);
    });

    it('highlights the steps of a stage when the stage is selected instead of a step', () => {
        render({selectedStage: 'ai'});

        expect(rows().filter(row => row.classList.contains('path__row--in-stage')).length).toBe(2);
        expect(page.querySelectorAll('.path__row--timed').length).toBe(0);
        expect(page.querySelectorAll('.path__participant--active').length).toBe(0);
    });
});
