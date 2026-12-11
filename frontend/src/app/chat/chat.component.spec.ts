import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { By } from '@angular/platform-browser';

import { ChatComponent } from './chat.component';
import { ChatService } from '../services/chat.service';

// Simple mock service
class MockChatService {
    sendQuestion = jasmine.createSpy('sendQuestion');
}

describe('ChatComponent (standalone, new UI)', () => {
    let component: ChatComponent;
    let fixture: any;
    let chatService: MockChatService;

    beforeEach(async () => {
        await TestBed.configureTestingModule({
            imports: [ChatComponent],
            providers: [{ provide: ChatService, useClass: MockChatService }]
        }).compileComponents();

        fixture = TestBed.createComponent(ChatComponent);
        component = fixture.componentInstance;
        chatService = TestBed.inject(ChatService) as unknown as MockChatService;
        fixture.detectChanges();
    });

    it('should create with welcome bubble and date', () => {
        expect(component).toBeTruthy();

        const welcome = fixture.debugElement.query(By.css('.welcome-bubble'));
        const date = fixture.debugElement.query(By.css('.welcome-date'));
        expect(welcome).toBeTruthy();
        expect(date).toBeTruthy();

        // conversation initially empty (welcome is static element)
        expect(component.conversation.length).toBe(0);
        expect(component.loading).toBeFalse();
        expect(component.question).toBe('');
    });

    it('should keep Ask button disabled for empty/whitespace question', () => {
        // empty
        component.question = '';
        fixture.detectChanges();
        let btn: HTMLButtonElement = fixture.nativeElement.querySelector('.input-area .ask-btn');
        expect(btn.disabled).toBeTrue();

        // whitespace
        const input: HTMLInputElement = fixture.nativeElement.querySelector('.input-area .user-input');
        input.value = '   ';
        input.dispatchEvent(new Event('input'));
        fixture.detectChanges();
        btn = fixture.nativeElement.querySelector('.input-area .ask-btn');
        expect(btn.disabled).toBeTrue();
    });


    it('should show error bot bubble and fallback data on error path', () => {
        chatService.sendQuestion.and.returnValue(throwError(() => new Error('Network')));
        component.question = 'Will fail';
        fixture.detectChanges();

        component.ask();
        fixture.detectChanges();

        // error bubble added as bot message under user prompt
        expect(component.conversation.length).toBe(2);
        const lastBot = component.conversation[1];
        expect(lastBot.type).toBe('bot');
        expect(lastBot.text).toContain('Error');

    });
});