import {Injectable, OnInit} from '@angular/core';
import {HttpClient, HttpParams} from "@angular/common/http";
import {ChatGroupDto, Conversation, EventDTO, Page} from "../model/chat-history-model";
import {BehaviorSubject} from "rxjs";
import {NotificationService} from "./notification-service";

const PAGE_SIZE = 10;

@Injectable({
    providedIn: 'root',
})
export class ChatHistoryService {

    public isMoreChatsButtonDisabled = true;
    public chatHistory$ = new BehaviorSubject<ChatGroupDto[]>([]);
    private page: number = 0;

    constructor(private httpClient: HttpClient,
                private notificationService: NotificationService) {
    }

    public fetchChatHistoryRow(groupId: number) {
        this.httpClient.get<ChatGroupDto>(`/api/chat-history/meta-data/${groupId}`).subscribe({
                next: (data) => {
                    const forUpdate = this.chatHistory$.getValue();
                    forUpdate.unshift(data)
                    this.chatHistory$.next(forUpdate);
                },
                error: (err) => {
                    this.notificationService.notifyError("Data Fetch Error", "Chat History could not be loaded");
                    console.error(err);
                }
            }
        )
    }

    public fetchChatHistory(page?: number) {
        if (page) this.page = this.page += 1;
        const params = new HttpParams()
            .set('page', this.page)
            .set('size', PAGE_SIZE)

        this.httpClient.get<Page<ChatGroupDto>>("/api/chat-history/all", {params}).subscribe({
            next: (data) => {
                if (data.content.length > PAGE_SIZE) this.isMoreChatsButtonDisabled = false;
                const actualHistory = this.chatHistory$.getValue();
                actualHistory.push(...data.content);
                this.chatHistory$.next(actualHistory);
            },
            error: (err) => {
                this.notificationService.notifyError("Data Fetch Error", "Nex page of chat History could not be loaded");
                console.error(err);
            }
        })
    }
}
