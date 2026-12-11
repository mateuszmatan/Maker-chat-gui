import {Injectable} from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {BehaviorSubject} from 'rxjs';
import {
    ChatBubble,
    ChatGroupDto,
    ChatResponse,
    Conversation,
    DataTable,
    getBasicMessage,
    lotDomainsWelcomeText, oneDomainWelcomeText,
    DataTableResponse
} from "../model/chat-history-model";
import {map} from "rxjs/operators";
import {ChatHistoryService} from "./chat-history-service";
import {NotificationService} from "./notification-service";
import {UserService} from "./user-service";

@Injectable({
    providedIn: 'root'
})
export class ChatService {
    welcomeMessage$: BehaviorSubject<ChatBubble> = new BehaviorSubject(getBasicMessage());
    conversation$: BehaviorSubject<Conversation> = new BehaviorSubject({
        groupId: undefined,
        actualMessages: [] as ChatBubble[]
    } as Conversation);
    isChatLoading$: BehaviorSubject<boolean> = new BehaviorSubject(false);

    constructor(private http: HttpClient,
                private chatHistoryService: ChatHistoryService,
                private notificationService: NotificationService,
                private userService: UserService) {
        this.assignWelcomeMessage();
    }

    assignWelcomeMessage() {
        this.userService.userData$.subscribe(userData => {
            const conversation = this.conversation$.getValue();
            if (userData.domains && userData.domains.length > 1) {
                this.welcomeMessage$.next({...getBasicMessage(), text: lotDomainsWelcomeText});
                conversation.actualMessages.push(this.welcomeMessage$.getValue());
                this.conversation$.next(conversation);
            } else if (userData.domains && userData.domains.length == 1) {
                this.welcomeMessage$.next({...getBasicMessage(), text: oneDomainWelcomeText(userData.domains[0].name)});
                conversation.actualMessages.push(this.welcomeMessage$.getValue());
                this.conversation$.next(conversation);
            }
        });
    };

    createNewChat() {
        const actualDomains = this.userService.userData$.getValue().domains
        if (actualDomains.length === 1) {
            this.conversation$.next({
                groupId: undefined,
                actualMessages: [this.welcomeMessage$.getValue()],
                conversationDomain: actualDomains[0]
            } as Conversation);
        } else {
            this.conversation$.next({
                groupId: undefined,
                actualMessages: [this.welcomeMessage$.getValue()],
                conversationDomain: undefined
            } as Conversation);
        }
    }

    sendQuestion(question: string) {
        const userBubble: ChatBubble = {
            type: 'user',
            text: question,
            timestamp: new Date(),
            dataTable: undefined
        };

        const actualConversation = this.conversation$.getValue();
        actualConversation.actualMessages.push(userBubble);
        this.conversation$.next(actualConversation)

        let params = {};

        const conversationDomainId = this.conversation$.getValue().conversationDomain?.id;
        if (this.conversation$.getValue().groupId) {
            const groupId = this.conversation$.getValue().groupId;
            if (!conversationDomainId) {
                this.notificationService.notifyError("Domain Error", "Domain was not picked.")
                throw new Error("Domain was not picked.")
            }
            params = {question, groupId, domainId: conversationDomainId};
        } else {
            params = {question, domainId: conversationDomainId};
        }

        this.http.post<ChatResponse>('/api/chat', params)
            .pipe(map(response => ({
                ...response, dataTable: this.parseDataTable(response.dataTable)
            })))
            .subscribe({
                next: (response) => {

                    const actualConversation = this.conversation$.getValue();
                    const isNewCHat = actualConversation.groupId === undefined;
                    actualConversation.groupId = response.groupId;

                    // When KDB (or SQL validation) fails, `message` holds the error text and
                    // `sql` / `kdbSql` still carry what was generated, so they are shown together.
                    const botDefault: ChatBubble = {
                        type: 'bot',
                        text: response.message,
                        timestamp: new Date(),
                        dataTable: response.dataTable,
                        eventId: response.eventId,
                        sql: response.sql,
                        kdbSql: response.kdbSql
                    };

                    actualConversation.actualMessages.push(botDefault)
                    this.conversation$.next(actualConversation)

                    if (isNewCHat) {
                        this.chatHistoryService.fetchChatHistoryRow(response.groupId);
                    }
                },
                error: (err: any) => {
                    console.error('Chat error:', err);

                    // If the backend still sent a JSON body (message / sql / kdbSql), use it
                    const body = err && typeof err.error === 'object' && err.error !== null ? err.error : undefined;
                    const errorText: string = body?.message ?? 'Error occurred during response generation.';

                    const botError: ChatBubble = {
                        type: 'bot',
                        text: errorText,
                        timestamp: new Date(),
                        dataTable: undefined,
                        eventId: body?.eventId,
                        sql: body?.sql,
                        kdbSql: body?.kdbSql
                    };
                    const actualConversation = this.conversation$.getValue();
                    actualConversation.actualMessages.push(botError);
                    this.notificationService.notifyError("Chat Error", errorText);
                    this.conversation$.next(actualConversation);
                    this.isChatLoading$.next(false);
                },
                complete: () => {
                    this.isChatLoading$.next(false);
                }
            });
    }

    parseDataTable(inputData: DataTableResponse): DataTable | undefined {
        if (!inputData || !inputData.dataTableDetails || !inputData.dataTableDetails.headers) return undefined;
        const headers = inputData.dataTableDetails.headers;
        const rawRows = inputData.dataTableDetails.rows ?? [];
        const rows = rawRows.map((row: { [key: string]: string }) => headers.map((h: string) => row[h] ?? ''));
        return {
            eventId: inputData.dataTableDetails.eventId,
            actualCount: inputData.actualCount,
            totalCount: inputData.totalCount,
            headers,
            rows
        };
    }

    loadHistoricalConversation(groupId: number, domainId: number) {
        this.isChatLoading$.next(true);
        const userDomain = this.userService.userData$.getValue().domains.filter(userDomain => userDomain.id === domainId)[0];
        if (!userDomain) {
            this.notificationService.notifyError("Historical chat domain", "user dont have historical domain.");
            throw new Error("User dont have such domain");
        }

        const conversation = {
            groupId: groupId,
            actualMessages: [],
            conversationDomain: userDomain
        } as Conversation;

        const onlyWelcomeMessage = this.conversation$.getValue().actualMessages[0];
        this.conversation$.next({...this.conversation$.getValue(), actualMessages: [onlyWelcomeMessage]});

        this.http.get<ChatGroupDto>(`/api/chat-history/detailed/${groupId}`)
            .pipe(map((response: ChatGroupDto) => ({
                ...response, chatGroupEvents: response.chatGroupEvents?.map((event => ({
                    ...event, responseDataTable: this.parseDataTable(event.responseDataTable)
                })))
            })))
            .subscribe({
                next: (response) => {

                    const botTimestamp = response.chatGroupEvents[0].requestTimestamp ?? new Date();

                    conversation.actualMessages.push({...this.welcomeMessage$.getValue(), timestamp: botTimestamp});

                    response.chatGroupEvents.forEach(event => {
                        conversation.actualMessages.push({
                            type: "user",
                            text: event.requestMessage,
                            timestamp: event.requestTimestamp,
                            dataTable: undefined,
                            eventId: event.eventId
                        } as ChatBubble);

                        conversation.actualMessages.push({
                            type: "bot",
                            text: event.responseMessage,
                            timestamp: event.requestTimestamp,
                            dataTable: event.responseDataTable,
                            sql: event.executedSql,
                            kdbSql: event.executedKdbSql
                        } as ChatBubble)
                    });

                    this.conversation$.next(conversation)
                },
                error: (error) => {
                    console.error(error)
                    conversation.actualMessages.push({
                        type: "bot",
                        text: "Some unknown error occurred during loading historical chat, please check console",
                        timestamp: new Date,
                        dataTable: undefined
                    } as ChatBubble)
                    this.notificationService.notifyError("Chat Error", "Some unknown error occurred during loading historical chat, please check console");
                    this.conversation$.next(conversation)
                    this.isChatLoading$.next(false);
                },
                complete: () => {
                    this.isChatLoading$.next(false);
                }
            })
    }
}
