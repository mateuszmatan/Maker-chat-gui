import {Component, Input} from '@angular/core';
import {ChatService} from "../../services/chat.service";
import {HttpClient} from "@angular/common/http";
import {BbhDatePipe} from "../../pipes/bbh-date-pipe";

@Component({
    selector: 'app-chat-history-event',
    imports: [
        BbhDatePipe
    ],
    templateUrl: './chat-history-event.html',
    styleUrl: './chat-history-event.css',
})
export class ChatHistoryEvent {

    @Input({required: true})
    groupId: number = 0;

    @Input({required: true})
    title: string = '';

    @Input({required: true})
    domainId: number = 0;

    @Input({required: true})
    timestamp: Date = new Date()

    constructor(private chatService: ChatService) {
    }

    loadChat() {
        if(!this.chatService.isChatLoading$.getValue()){
            this.chatService.loadHistoricalConversation(this.groupId, this.domainId);
        }
    }
}
