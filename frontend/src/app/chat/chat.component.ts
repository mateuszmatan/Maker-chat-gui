import {Component, ViewChild, ElementRef, OnInit} from '@angular/core';
import {CommonModule} from '@angular/common';
import {FormsModule} from '@angular/forms';
import {ChatService} from '../services/chat.service';
import {ChatBubbleComponent} from "./chat-bubble-component/chat-bubble-component";
import {ChatHistoryComponent} from "./chat-history-component/chat-history-component";
import {SvgIconComponent} from "angular-svg-icon";
import {V6TooltipModule} from "@v6/v6-other-components";
import {DomainPicker} from "./domain-picker/domain-picker";

@Component({
    selector: 'app-chat',
    standalone: true,
    imports: [
        CommonModule,
        FormsModule,
        ChatBubbleComponent,
        ChatHistoryComponent,
        SvgIconComponent,
        V6TooltipModule,
        DomainPicker
    ],
    templateUrl: './chat.component.html',
    styleUrls: ['./chat.component.css']
})
export class ChatComponent implements OnInit {
    @ViewChild('scrollAnchor') private scrollAnchor?: ElementRef<HTMLElement>;
    question = '';

    constructor(protected chatService: ChatService,) {
    }

    ngOnInit(): void {
        this.chatService.conversation$.subscribe(e => {
            if (!e.conversationDomain) this.question = ''
            this.showNewestMessage();
        })
        this.chatService.isChatLoading$.subscribe(() => this.showNewestMessage());
    }

    private showNewestMessage(): void {
        setTimeout(() => this.scrollAnchor?.nativeElement.scrollIntoView({block: 'end'}));
    }


    ask(): void {
        const q = this.question.trim();
        if (!q) {
            return;
        }

        this.chatService.isChatLoading$.next(true);

        this.question = '';

        this.chatService.sendQuestion(q);
    }

    onEnterKey(event: Event) {
        event.preventDefault()

        if (this.chatService.isChatLoading$.getValue() || !this.question || !this.question.trim()) {
            return
        }

        this.ask()
    }
}