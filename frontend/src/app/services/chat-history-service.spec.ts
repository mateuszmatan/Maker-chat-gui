import {provideHttpClient} from '@angular/common/http';
import {HttpTestingController, provideHttpClientTesting} from '@angular/common/http/testing';
import {TestBed} from '@angular/core/testing';
import {ChatGroupDto} from '../model/chat-history-model';
import {ChatHistoryService} from './chat-history-service';
import {NotificationService} from './notification-service';

describe('ChatHistoryService', () => {
    let service: ChatHistoryService;
    let http: HttpTestingController;
    let notifications: jasmine.SpyObj<NotificationService>;

    const chat = (groupId: number): ChatGroupDto => ({
        groupId,
        userId: 5,
        groupName: `Chat ${groupId}`,
        domainId: 2,
        createdTimestamp: new Date(2026, 0, groupId),
        updatedTimestamp: undefined,
        chatGroupEvents: [],
    });
    const chats = (count: number, firstGroupId = 1): ChatGroupDto[] =>
        Array.from({length: count}, (_, index) => chat(firstGroupId + index));
    const historyPage = (content: ChatGroupDto[]) => ({content, totalElements: 25, totalPages: 3, size: 10, number: 0});
    const expectPage = (pageNumber: string) => {
        const request = http.expectOne(candidate => candidate.url === '/api/chat-history/all');
        expect(request.request.params.get('page')).toBe(pageNumber);
        expect(request.request.params.get('size')).toBe('10');
        return request;
    };
    const titles = () => service.chatHistory$.getValue().map(group => group.groupName);

    beforeEach(() => {
        notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['notifyError']);
        TestBed.configureTestingModule({
            providers: [
                provideHttpClient(),
                provideHttpClientTesting(),
                {provide: NotificationService, useValue: notifications},
            ],
        });
        service = TestBed.inject(ChatHistoryService);
        http = TestBed.inject(HttpTestingController);
        spyOn(console, 'error');
    });

    afterEach(() => http.verify());

    it('loads the first page of chats and offers more after a full page', () => {
        service.fetchChatHistory();
        expectPage('0').flush(historyPage(chats(10)));

        expect(titles().length).toBe(10);
        expect(service.isMoreChatsButtonDisabled).toBeFalse();
    });

    it('appends the next page and stops offering more after a partial page', () => {
        service.fetchChatHistory();
        expectPage('0').flush(historyPage(chats(10)));

        service.fetchChatHistory(10);
        expectPage('1').flush(historyPage(chats(3, 11)));

        expect(titles().length).toBe(13);
        expect(titles()[12]).toBe('Chat 13');
        expect(service.isMoreChatsButtonDisabled).toBeTrue();
    });

    it('keeps the loaded chats and reports the failure when a page cannot be loaded', () => {
        service.fetchChatHistory();
        expectPage('0').flush(historyPage(chats(2)));

        service.fetchChatHistory(10);
        expectPage('1').flush('unavailable', {status: 503, statusText: 'Service Unavailable'});

        expect(titles()).toEqual(['Chat 1', 'Chat 2']);
        expect(notifications.notifyError).toHaveBeenCalledTimes(1);
        expect(notifications.notifyError.calls.mostRecent().args[0]).toBe('Data Fetch Error');
    });

    it('puts a newly created chat at the top of the history', () => {
        service.fetchChatHistory();
        expectPage('0').flush(historyPage(chats(2)));

        service.fetchChatHistoryRow(40);
        http.expectOne('/api/chat-history/meta-data/40').flush(chat(40));

        expect(titles()).toEqual(['Chat 40', 'Chat 1', 'Chat 2']);
    });

    it('reports a failure to load a newly created chat', () => {
        service.fetchChatHistoryRow(40);
        http.expectOne('/api/chat-history/meta-data/40').flush('missing', {status: 404, statusText: 'Not Found'});

        expect(titles()).toEqual([]);
        expect(notifications.notifyError).toHaveBeenCalledOnceWith('Data Fetch Error', 'Chat History could not be loaded');
    });
});
