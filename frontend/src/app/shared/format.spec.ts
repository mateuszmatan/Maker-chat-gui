import {HttpErrorResponse} from '@angular/common/http';
import {
    apiErrorDetail,
    daysAgo,
    formatDay,
    formatClock,
    formatDuration,
    formatPercent,
    isoDate,
    parseIsoDay,
    selectedTabIndex,
} from './format';

describe('format helpers', () => {
    it('writes dates for the API and for the screen', () => {
        const day = new Date(2026, 0, 9, 23, 59);

        expect(isoDate(day)).toBe('2026-01-09');
        expect(formatDay(day)).toBe('01/09/2026');
        expect(formatDay(parseIsoDay('2026-12-31'))).toBe('12/31/2026');
    });

    it('counts days back from midnight of the given day', () => {
        const today = new Date(2026, 2, 1, 15, 30);

        expect(isoDate(daysAgo(0, today))).toBe('2026-03-01');
        expect(isoDate(daysAgo(29, today))).toBe('2026-01-31');
        expect(daysAgo(0, today).getHours()).toBe(0);
    });

    it('shows short durations in milliseconds and longer ones in seconds', () => {
        expect(formatDuration(0)).toBe('0 ms');
        expect(formatDuration(999)).toBe('999 ms');
        expect(formatDuration(1000)).toBe('1.00 s');
        expect(formatDuration(3662)).toBe('3.66 s');
        expect(formatDuration(null)).toBe('–');
        expect(formatDuration(undefined)).toBe('–');
    });

    it('shows the time of day of a step with milliseconds', () => {
        expect(formatClock('2026-12-11T14:49:50.006')).toBe('14:49:50.006');
        expect(formatClock('2026-12-11T04:05:09')).toBe('04:05:09.000');
    });

    it('shows percentages with one decimal', () => {
        expect(formatPercent(27.27)).toBe('27.3%');
        expect(formatPercent(0)).toBe('0.0%');
    });

    it('reads the detail of a problem document and falls back otherwise', () => {
        const problem = new HttpErrorResponse({status: 409, error: {detail: 'The active prompt cannot be deleted.'}});

        expect(apiErrorDetail(problem, 'fallback')).toBe('The active prompt cannot be deleted.');
        expect(apiErrorDetail(new HttpErrorResponse({status: 500, error: 'plain text'}), 'fallback')).toBe('fallback');
        expect(apiErrorDetail(new HttpErrorResponse({status: 400, error: {detail: '  '}}), 'fallback')).toBe('fallback');
        expect(apiErrorDetail(new Error('offline'), 'fallback')).toBe('fallback');
    });

    it('understands a tab selection given as an index, an object or a label', () => {
        const labels = ['Prompts', 'Users and roles', 'Metrics'];

        expect(selectedTabIndex(2, labels, 0)).toBe(2);
        expect(selectedTabIndex({index: 1}, labels, 0)).toBe(1);
        expect(selectedTabIndex({selectedTabIndex: 2}, labels, 0)).toBe(2);
        expect(selectedTabIndex({label: 'Metrics'}, labels, 0)).toBe(2);
        expect(selectedTabIndex({label: 'Unknown'}, labels, 1)).toBe(1);
        expect(selectedTabIndex(undefined, labels, 1)).toBe(1);
    });
});
