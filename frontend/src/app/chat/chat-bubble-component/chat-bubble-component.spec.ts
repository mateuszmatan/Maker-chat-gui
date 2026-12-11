import {NO_ERRORS_SCHEMA} from '@angular/core';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {ChatBubble, DataTable} from '../../model/chat-history-model';
import {BbhDatePipe} from '../../pipes/bbh-date-pipe';
import {ChatBubbleComponent} from './chat-bubble-component';

describe('ChatBubbleComponent', () => {
    let fixture: ComponentFixture<ChatBubbleComponent>;
    let page: HTMLElement;

    const sentAt = new Date(2026, 2, 5, 14, 7);
    const table: DataTable = {eventId: 71, headers: ['pair', 'trades'], rows: [['EUR/USD', '412']], totalCount: 80, actualCount: 1};
    const show = (message: Partial<ChatBubble>): void => {
        fixture.componentInstance.msg = {type: 'bot', text: '', timestamp: sentAt, dataTable: undefined, ...message};
        fixture.detectChanges();
        page = fixture.nativeElement;
    };
    const child = <T>(selector: string): T | null => page.querySelector(selector) as unknown as T | null;

    beforeEach(() => {
        TestBed.overrideComponent(ChatBubbleComponent, {set: {imports: [BbhDatePipe], schemas: [NO_ERRORS_SCHEMA]}});
        fixture = TestBed.createComponent(ChatBubbleComponent);
    });

    it('shows a question of the user with the time it was asked', () => {
        show({type: 'user', text: 'Total **volume** by month?'});

        expect(page.querySelector('.user-message')?.textContent?.trim()).toBe('Total **volume** by month?');
        expect(page.querySelector('.user-date')?.textContent?.trim()).toBe('03/05/2026 14:07');
        expect(page.querySelector('app-feedback')).toBeNull();
    });

    it('renders the marked part of an answer in bold', () => {
        show({text: 'You are in the **Foreign Exchange** domain.'});

        const parts = Array.from(page.querySelectorAll<HTMLElement>('.bot-message span'));
        expect(parts.map(part => part.textContent)).toEqual(['You are in the ', 'Foreign Exchange', ' domain.']);
        expect(parts.map(part => part.style.fontWeight)).toEqual(['', 'bold', '']);
        expect(page.querySelector('.bot-date')?.textContent?.trim()).toBe('03/05/2026 14:07');
    });

    it('offers the SQL and feedback of a text answer only when they exist', () => {
        show({text: 'No rows were found.'});
        expect(page.querySelector('app-sql-bubble')).toBeNull();
        expect(page.querySelector('app-feedback')).toBeNull();

        show({text: 'No rows were found.', sql: 'SELECT 1 FROM dual', eventId: 71});
        expect(child<{ sqlCode: string }>('app-sql-bubble')?.sqlCode).toBe('SELECT 1 FROM dual');
        expect(child<{ eventId: number }>('app-feedback')?.eventId).toBe(71);
    });

    it('shows a data answer as a result table with a note about the rows left out', () => {
        show({dataTable: table, sql: 'SELECT pair, trades FROM fx_trades', eventId: 71});

        const result = child<{ result: DataTable; eventId: number }>('app-result');
        expect(result?.result).toBe(table);
        expect(result?.eventId).toBe(71);
        expect(page.querySelector('.out-off-message')?.textContent?.replace(/\s+/g, ' ').trim())
            .toBe('Displaying 1 out of 80 rows. To see more, export to CSV/XLS');
        expect(child<{ sqlCode: string }>('app-sql-bubble')?.sqlCode).toBe('SELECT pair, trades FROM fx_trades');
        expect(child<{ eventId: number }>('app-feedback')?.eventId).toBe(71);
    });

    it('leaves the note out when every row is displayed', () => {
        show({dataTable: {...table, totalCount: 1}});

        expect(page.querySelector('app-result')).not.toBeNull();
        expect(page.querySelector('.out-off-message')).toBeNull();
        expect(page.querySelector('app-feedback')).toBeNull();
    });

    it('treats a message without text as empty', () => {
        show({text: undefined});

        expect(fixture.componentInstance.textParts).toEqual([]);
        expect(page.querySelectorAll('.bot-message span').length).toBe(0);
    });

    it('falls back to an error text for a message of an unknown kind', () => {
        show({type: 'system' as ChatBubble['type'], text: 'ignored'});

        expect(page.querySelector('.bot-message')?.textContent?.trim()).toBe('Some unknown error occurred.');
    });
});
