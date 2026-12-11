import {CommonModule} from '@angular/common';
import {NO_ERRORS_SCHEMA} from '@angular/core';
import {ComponentFixture, fakeAsync, TestBed, tick} from '@angular/core/testing';
import {FormsModule} from '@angular/forms';
import {BehaviorSubject} from 'rxjs';
import {ChatBubble, Conversation} from '../model/chat-history-model';
import {ChatService} from '../services/chat.service';
import {ChatComponent} from './chat.component';

describe('ChatComponent', () => {
    let fixture: ComponentFixture<ChatComponent>;
    let component: ChatComponent;
    let page: HTMLElement;
    let chatService: {
        conversation$: BehaviorSubject<Conversation>;
        isChatLoading$: BehaviorSubject<boolean>;
        sendQuestion: jasmine.Spy;
        createNewChat: jasmine.Spy;
    };

    const welcome: ChatBubble = {type: 'bot', text: 'Welcome to AIden!', timestamp: new Date(), dataTable: undefined};
    const question: ChatBubble = {type: 'user', text: 'Total volume?', timestamp: new Date(), dataTable: undefined};
    const fx = {id: 2, name: 'Foreign Exchange'};
    const askButton = (): HTMLButtonElement => page.querySelector('.chat-input__ask') as HTMLButtonElement;

    beforeEach(() => {
        chatService = {
            conversation$: new BehaviorSubject<Conversation>({groupId: undefined, conversationDomain: fx, actualMessages: [welcome, question]}),
            isChatLoading$: new BehaviorSubject(false),
            sendQuestion: jasmine.createSpy('sendQuestion'),
            createNewChat: jasmine.createSpy('createNewChat'),
        };
        TestBed.configureTestingModule({providers: [{provide: ChatService, useValue: chatService}]})
            .overrideComponent(ChatComponent, {set: {imports: [CommonModule, FormsModule], schemas: [NO_ERRORS_SCHEMA]}});
        fixture = TestBed.createComponent(ChatComponent);
        component = fixture.componentInstance;
        fixture.detectChanges();
        page = fixture.nativeElement;
    });

    it('shows the welcome message, the domain picker and the rest of the conversation', () => {
        expect(page.querySelectorAll('app-chat-bubble-component').length).toBe(2);
        expect(page.querySelector('app-domain-picker')).not.toBeNull();
        expect(page.querySelector('chat-history-component')).not.toBeNull();
        expect(page.querySelector('.chat-loading')).toBeNull();
    });

    it('sends the trimmed question, clears the input and shows the waiting message', () => {
        component.question = '  Total volume by month  ';
        component.ask();
        fixture.detectChanges();

        expect(chatService.sendQuestion).toHaveBeenCalledOnceWith('Total volume by month');
        expect(component.question).toBe('');
        expect(chatService.isChatLoading$.getValue()).toBeTrue();
        expect(page.querySelector('.chat-loading')?.textContent).toContain('Please wait while data is loading');
    });

    it('does not send an empty question', () => {
        component.question = '   ';
        component.ask();
        component.onEnterKey(new Event('keydown'));

        expect(chatService.sendQuestion).not.toHaveBeenCalled();
    });

    it('sends on Enter unless an answer is still being loaded', () => {
        component.question = 'Total volume?';
        chatService.isChatLoading$.next(true);
        component.onEnterKey(new Event('keydown'));
        expect(chatService.sendQuestion).not.toHaveBeenCalled();

        chatService.isChatLoading$.next(false);
        component.onEnterKey(new Event('keydown'));
        expect(chatService.sendQuestion).toHaveBeenCalledOnceWith('Total volume?');
    });

    it('enables Ask only with a question and a chosen domain', () => {
        expect(askButton().disabled).toBeTrue();

        component.question = 'Total volume?';
        fixture.detectChanges();
        expect(askButton().disabled).toBeFalse();

        chatService.conversation$.next({groupId: undefined, conversationDomain: undefined, actualMessages: [welcome]});
        fixture.detectChanges();
        expect(component.question).toBe('');
        expect(askButton().disabled).toBeTrue();
        expect(page.querySelector<HTMLInputElement>('.user-input')?.readOnly).toBeTrue();
    });

    it('starts a new chat from the toolbar', () => {
        page.querySelector<HTMLButtonElement>('.chat-toolbar .btn')?.click();

        expect(chatService.createNewChat).toHaveBeenCalled();
    });

    it('brings the newest message into view', fakeAsync(() => {
        const anchor = page.querySelector('.chat-messages__column > div:last-child') as HTMLElement;
        const scrolled = spyOn(anchor, 'scrollIntoView');

        chatService.conversation$.next({groupId: 5, conversationDomain: fx, actualMessages: [welcome, question, question]});
        tick();

        expect(scrolled).toHaveBeenCalledWith({block: 'end'});
    }));
});
