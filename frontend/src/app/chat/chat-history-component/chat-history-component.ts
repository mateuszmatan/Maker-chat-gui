import {Component, OnInit} from '@angular/core';
import {ChatHistoryEvent} from "../chat-history-event/chat-history-event";
import {ChatHistoryService} from "../../services/chat-history-service";
import {AsyncPipe, DatePipe} from "@angular/common";
import {BehaviorSubject} from "rxjs";
import {ChatGroupDto} from "../../model/chat-history-model";
import {UserService} from "../../services/user-service";
import {ChatService} from "../../services/chat.service";
import {SvgIconComponent} from "angular-svg-icon";
@Component({
    selector: 'chat-history-component',
    imports: [
        ChatHistoryEvent,
        AsyncPipe,
        SvgIconComponent,
    ],
    templateUrl: './chat-history-component.html',
    styleUrl: './chat-history-component.css',
})
export class ChatHistoryComponent  implements OnInit{

    constructor(protected chatHistoryService: ChatHistoryService, protected chatService: ChatService) {
    }

    ngOnInit(): void {
        this.chatHistoryService.fetchChatHistory();
    }
}
