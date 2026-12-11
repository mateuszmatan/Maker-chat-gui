import {provideHttpClient} from '@angular/common/http';
import {HttpTestingController, provideHttpClientTesting} from '@angular/common/http/testing';
import {TestBed} from '@angular/core/testing';
import {BehaviorSubject} from 'rxjs';
import {UserInfo} from '../model/chat-history-model';
import {ChatHistoryService} from './chat-history-service';
import {ChatService} from './chat.service';
import {NotificationService} from './notification-service';
import {UserService} from './user-service';

describe('ChatService', () => {
    let service: ChatService;
    let http: HttpTestingController;
    let history: jasmine.SpyObj<ChatHistoryService>;
    let notifications: jasmine.SpyObj<NotificationService>;
    let userData$: BehaviorSubject<UserInfo>;

    const fx = {id: 2, name: 'Foreign Exchange'};
    const fa = {id: 3, name: 'Fund Accounting'};
    const tableAnswer = {
        message: undefined,
        dataTable: {
            dataTableDetails: {eventId: 71, headers: ['pair', 'trades'], rows: [{pair: 'EUR/USD', trades: '412'}, {pair: 'USD/JPY'}]},
            totalCount: 80,
            actualCount: 2,
        },
        groupId: 9,
        eventId: 71,
        sql: 'SELECT pair, trades FROM fx_trades',
        kdbSql: 'select pair, trades from fx_trades',
    };

    const start = (domains: { id: number; name: string }[]): void => {
        userData$ = new BehaviorSubject<UserInfo>({name: 'ANN', domains});
        history = jasmine.createSpyObj<ChatHistoryService>('ChatHistoryService', ['fetchChatHistoryRow']);
        notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['notifyError']);
        TestBed.configureTestingModule({
            providers: [
                provideHttpClient(),
                provideHttpClientTesting(),
                {provide: ChatHistoryService, useValue: history},
                {provide: NotificationService, useValue: notifications},
                {provide: UserService, useValue: {userData$}},
            ],
        });
        service = TestBed.inject(ChatService);
        http = TestBed.inject(HttpTestingController);
        spyOn(console, 'error');
    };
    const messages = () => service.conversation$.getValue().actualMessages;
    const pickDomain = (domain: { id: number; name: string }): void =>
        service.conversation$.next({...service.conversation$.getValue(), conversationDomain: domain});

    afterEach(() => http.verify());

    it('welcomes a user with one domain by naming the domain', () => {
        start([fx]);

        expect(messages().length).toBe(1);
        expect(messages()[0].text).toContain('**Foreign Exchange**');
    });

    it('asks a user with several domains to select one', () => {
        start([fx, fa]);

        expect(messages()[0].text).toContain('Please select a domain');
    });

    it('posts a question of a new chat and shows the data table with the SQL', () => {
        start([fx, fa]);
        pickDomain(fx);

        service.sendQuestion('Total volume?');
        const request = http.expectOne('/api/chat');
        expect(request.request.body).toEqual({question: 'Total volume?', domainId: 2});
        request.flush(tableAnswer);

        const answer = messages()[2];
        expect(messages()[1]).toEqual(jasmine.objectContaining({type: 'user', text: 'Total volume?'}));
        expect(answer.dataTable).toEqual({eventId: 71, headers: ['pair', 'trades'], rows: [['EUR/USD', '412'], ['USD/JPY', '']], totalCount: 80, actualCount: 2});
        expect(answer.sql).toBe('SELECT pair, trades FROM fx_trades');
        expect(answer.eventId).toBe(71);
        expect(service.conversation$.getValue().groupId).toBe(9);
        expect(history.fetchChatHistoryRow).toHaveBeenCalledOnceWith(9);
        expect(service.isChatLoading$.getValue()).toBeFalse();
    });

    it('continues an existing chat with its group id and does not add a history row', () => {
        start([fx]);
        service.conversation$.next({groupId: 9, conversationDomain: fx, actualMessages: messages()});

        service.sendQuestion('And by month?');
        const request = http.expectOne('/api/chat');
        expect(request.request.body).toEqual({question: 'And by month?', groupId: 9, domainId: 2});
        request.flush({...tableAnswer, dataTable: null, message: 'No data'});

        expect(messages()[2]).toEqual(jasmine.objectContaining({type: 'bot', text: 'No data', dataTable: undefined}));
        expect(history.fetchChatHistoryRow).not.toHaveBeenCalled();
    });

    it('refuses to continue a chat that lost its domain', () => {
        start([fx, fa]);
        service.conversation$.next({groupId: 9, conversationDomain: undefined, actualMessages: messages()});

        expect(() => service.sendQuestion('And by month?')).toThrowError('Domain was not picked.');
        expect(notifications.notifyError).toHaveBeenCalledWith('Domain Error', 'Domain was not picked.');
    });

    it('shows the message, SQL and event of a failed answer and reports it', () => {
        start([fx]);
        pickDomain(fx);

        service.sendQuestion('Total volume?');
        http.expectOne('/api/chat').flush({message: 'kdb error', sql: 'SELECT 1', kdbSql: 'select 1', eventId: 72},
            {status: 500, statusText: 'Server Error'});

        expect(messages()[2]).toEqual(jasmine.objectContaining({type: 'bot', text: 'kdb error', sql: 'SELECT 1', eventId: 72}));
        expect(notifications.notifyError).toHaveBeenCalledWith('Chat Error', 'kdb error');
        expect(service.isChatLoading$.getValue()).toBeFalse();
    });

    it('falls back to a general message when a failed answer has no body', () => {
        start([fx]);
        pickDomain(fx);

        service.sendQuestion('Total volume?');
        http.expectOne('/api/chat').flush(null, {status: 502, statusText: 'Bad Gateway'});

        expect(messages()[2].text).toBe('Error occurred during response generation.');
    });

    it('starts a new chat with the only domain preselected, or without a domain when there are several', () => {
        start([fx]);
        service.createNewChat();
        expect(service.conversation$.getValue()).toEqual(jasmine.objectContaining({groupId: undefined, conversationDomain: fx}));
        expect(messages().length).toBe(1);

        userData$.next({name: 'ANN', domains: [fx, fa]});
        service.createNewChat();
        expect(service.conversation$.getValue().conversationDomain).toBeUndefined();
    });

    it('loads a previous chat with its questions and answers', () => {
        start([fx, fa]);

        service.loadHistoricalConversation(9, 2);
        http.expectOne('/api/chat-history/detailed/9').flush({
            groupId: 9,
            chatGroupEvents: [{
                eventId: 71, requestMessage: 'Total volume?', responseMessage: null, requestTimestamp: '2026-12-11T14:49:50',
                responseDataTable: tableAnswer.dataTable, executedSql: 'SELECT 1', executedKdbSql: 'select 1',
            }],
        });

        expect(service.conversation$.getValue()).toEqual(jasmine.objectContaining({groupId: 9, conversationDomain: fx}));
        expect(messages().map(message => message.type)).toEqual(['bot', 'user', 'bot']);
        expect(messages()[1].text).toBe('Total volume?');
        expect(messages()[2].dataTable?.rows[0]).toEqual(['EUR/USD', '412']);
        expect(messages()[2].sql).toBe('SELECT 1');
    });

    it('refuses to load a previous chat of a domain the user no longer has', () => {
        start([fx]);

        expect(() => service.loadHistoricalConversation(9, 3)).toThrowError('User dont have such domain');
        expect(notifications.notifyError).toHaveBeenCalled();
    });

    it('turns a missing or incomplete table into no table', () => {
        start([fx]);

        expect(service.parseDataTable(undefined as never)).toBeUndefined();
        expect(service.parseDataTable({dataTableDetails: {eventId: 1, headers: ['a'], rows: undefined}, totalCount: 0, actualCount: 0}))
            .toEqual({eventId: 1, headers: ['a'], rows: [], totalCount: 0, actualCount: 0});
    });
});
