import {AsyncPipe} from '@angular/common';
import {NO_ERRORS_SCHEMA} from '@angular/core';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {BehaviorSubject} from 'rxjs';
import {ChatGroupDto, Conversation} from '../../model/chat-history-model';
import {ChatHistoryService} from '../../services/chat-history-service';
import {ChatService} from '../../services/chat.service';
import {ChatHistoryComponent} from './chat-history-component';

describe('ChatHistoryComponent', () => {
    let fixture: ComponentFixture<ChatHistoryComponent>;
    let page: HTMLElement;
    let history: { chatHistory$: BehaviorSubject<ChatGroupDto[]>; isMoreChatsButtonDisabled: boolean; fetchChatHistory: jasmine.Spy };
    let conversation$: BehaviorSubject<Conversation>;

    const chat = (groupId: number): ChatGroupDto => ({
        groupId,
        userId: 5,
        groupName: `Chat ${groupId}`,
        domainId: 2,
        createdTimestamp: new Date(2026, 0, groupId),
        updatedTimestamp: undefined,
        chatGroupEvents: [],
    });
    const conversationIn = (domain?: { id: number; name: string }): Conversation =>
        ({groupId: undefined, conversationDomain: domain, actualMessages: []});
    const moreChats = (): HTMLButtonElement => page.querySelector('.more-chats') as HTMLButtonElement;
    const start = (chats: ChatGroupDto[], moreChatsDisabled: boolean, domain?: { id: number; name: string }): void => {
        history.chatHistory$.next(chats);
        history.isMoreChatsButtonDisabled = moreChatsDisabled;
        conversation$.next(conversationIn(domain));
        fixture = TestBed.createComponent(ChatHistoryComponent);
        fixture.detectChanges();
        page = fixture.nativeElement;
    };

    beforeEach(() => {
        history = {
            chatHistory$: new BehaviorSubject<ChatGroupDto[]>([]),
            isMoreChatsButtonDisabled: true,
            fetchChatHistory: jasmine.createSpy('fetchChatHistory'),
        };
        conversation$ = new BehaviorSubject(conversationIn());
        TestBed.configureTestingModule({
            providers: [
                {provide: ChatHistoryService, useValue: history},
                {provide: ChatService, useValue: {conversation$}},
            ],
        }).overrideComponent(ChatHistoryComponent, {set: {imports: [AsyncPipe], schemas: [NO_ERRORS_SCHEMA]}});
    });

    it('loads the first page of chats when it opens', () => {
        start([], true);

        expect(history.fetchChatHistory).toHaveBeenCalledOnceWith();
        expect(page.querySelector('.chat-history-empty')?.textContent).toBe('Your previous chats will appear here.');
        expect(page.querySelector('app-chat-history-event')).toBeNull();
    });

    it('lists every chat with its title, time and domain', () => {
        start([chat(3), chat(4)], true);

        const rows = Array.from(page.querySelectorAll('app-chat-history-event')) as unknown as
            { groupId: number; title: string; timestamp: Date; domainId: number }[];
        expect(rows.map(row => row.groupId)).toEqual([3, 4]);
        expect(rows[1].title).toBe('Chat 4');
        expect(rows[1].timestamp).toEqual(new Date(2026, 0, 4));
        expect(rows[1].domainId).toBe(2);
        expect(page.querySelector('.chat-history-empty')).toBeNull();
    });

    it('loads the next page when more chats are requested', () => {
        start([chat(3)], false, {id: 2, name: 'Foreign Exchange'});
        history.fetchChatHistory.calls.reset();

        expect(moreChats().disabled).toBeFalse();
        moreChats().click();

        expect(history.fetchChatHistory).toHaveBeenCalledOnceWith(10);
    });

    it('does not offer more chats when all are loaded or no domain is selected', () => {
        start([chat(3)], true, {id: 2, name: 'Foreign Exchange'});
        expect(moreChats().disabled).toBeTrue();

        start([chat(3)], false);
        expect(moreChats().disabled).toBeTrue();
    });
});
