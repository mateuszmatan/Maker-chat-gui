import {ComponentFixture, TestBed} from '@angular/core/testing';
import {BehaviorSubject} from 'rxjs';
import {ChatService} from '../../services/chat.service';
import {ChatHistoryEvent} from './chat-history-event';

describe('ChatHistoryEvent', () => {
    let fixture: ComponentFixture<ChatHistoryEvent>;
    let page: HTMLElement;
    let chatService: { isChatLoading$: BehaviorSubject<boolean>; loadHistoricalConversation: jasmine.Spy };

    const open = (): void => (page.querySelector('.chat-history-item') as HTMLButtonElement).click();

    beforeEach(() => {
        chatService = {
            isChatLoading$: new BehaviorSubject(false),
            loadHistoricalConversation: jasmine.createSpy('loadHistoricalConversation'),
        };
        TestBed.configureTestingModule({providers: [{provide: ChatService, useValue: chatService}]});
        fixture = TestBed.createComponent(ChatHistoryEvent);
        fixture.componentRef.setInput('groupId', 9);
        fixture.componentRef.setInput('domainId', 2);
        fixture.componentRef.setInput('title', 'Total volume by month');
        fixture.componentRef.setInput('timestamp', new Date(2026, 2, 5, 14, 7));
        fixture.detectChanges();
        page = fixture.nativeElement;
    });

    it('shows the chat title and when the chat was created', () => {
        const title = page.querySelector('.chat-history-title') as HTMLElement;

        expect(title.textContent).toBe('Total volume by month');
        expect(title.title).toBe('Total volume by month');
        expect(page.querySelector('.chat-history-timestamp')?.textContent).toContain('03/05/2026');
    });

    it('opens the chat with its domain when it is selected', () => {
        open();

        expect(chatService.loadHistoricalConversation).toHaveBeenCalledOnceWith(9, 2);
    });

    it('does not open another chat while an answer is being loaded', () => {
        chatService.isChatLoading$.next(true);

        open();

        expect(chatService.loadHistoricalConversation).not.toHaveBeenCalled();
    });
});
