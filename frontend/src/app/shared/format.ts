import {HttpErrorResponse} from '@angular/common/http';

const MILLIS_PER_SECOND = 1000;

const twoDigits = (value: number): string => String(value).padStart(2, '0');

export const isoDate = (date: Date): string =>
    `${date.getFullYear()}-${twoDigits(date.getMonth() + 1)}-${twoDigits(date.getDate())}`;

export const formatDay = (date: Date): string =>
    `${twoDigits(date.getMonth() + 1)}/${twoDigits(date.getDate())}/${date.getFullYear()}`;

export const parseIsoDay = (isoDay: string): Date => {
    const [year, month, day] = isoDay.split('-').map(Number);
    return new Date(year, month - 1, day);
};

export const daysAgo = (days: number, today: Date = new Date()): Date =>
    new Date(today.getFullYear(), today.getMonth(), today.getDate() - days);

export const formatDuration = (millis: number | null | undefined): string => {
    if (millis === null || millis === undefined) {
        return '–';
    }
    return millis < MILLIS_PER_SECOND ? `${millis} ms` : `${(millis / MILLIS_PER_SECOND).toFixed(2)} s`;
};

export const formatClock = (isoDateTime: string): string => {
    const moment = new Date(isoDateTime);
    const clock = [moment.getHours(), moment.getMinutes(), moment.getSeconds()].map(twoDigits).join(':');
    return `${clock}.${String(moment.getMilliseconds()).padStart(3, '0')}`;
};

export const formatPercent = (percent: number): string => `${percent.toFixed(1)}%`;

export const apiErrorDetail = (failure: unknown, fallback: string): string => {
    const body = failure instanceof HttpErrorResponse ? failure.error : undefined;
    const detail = body && typeof body === 'object' ? (body as { detail?: unknown }).detail : undefined;
    return typeof detail === 'string' && detail.trim() ? detail : fallback;
};

export const selectedTabIndex = (selection: unknown, labels: string[], current: number): number => {
    if (typeof selection === 'number') {
        return selection;
    }
    if (selection && typeof selection === 'object') {
        const candidate = selection as { index?: unknown; selectedTabIndex?: unknown; label?: unknown };
        const index = [candidate.index, candidate.selectedTabIndex].find(value => typeof value === 'number');
        if (typeof index === 'number') {
            return index;
        }
        const byLabel = labels.indexOf(String(candidate.label));
        if (byLabel >= 0) {
            return byLabel;
        }
    }
    return current;
};
