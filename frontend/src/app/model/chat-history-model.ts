export interface Page<T> {
    content: T[],
    totalElements: number;
    totalPages: number;
    size: number;
    number: number;
}

export interface ChatGroupDto {
    groupId: number;
    userId: number;
    groupName: string;
    domainId: number;
    createdTimestamp: Date;
    updatedTimestamp: Date | undefined;
    chatGroupEvents: EventDTO[];
}

export interface EventDTO {
    eventId: number,
    requestId: string;
    userId: number;
    requestMessage: string;
    responseMessage: string | undefined;
    responseDataTable: DataTableResponse;
    executedSql?: string;
    executedKdbSql?: string;
    requestTimestamp: Date;
    responseTimestamp: Date;
}

export interface DataTableResponse {
    dataTableDetails: DataTableDetails;
    totalCount: number;
    actualCount: number;
}

export type BubbleType = 'user' | 'bot';

export interface Conversation {
    groupId: number | undefined;
    conversationDomain: UserDomain | undefined;
    actualMessages: ChatBubble[];
}

export interface ChatBubble {
    type: BubbleType;
    text: string | undefined;
    timestamp: Date;
    withNewChatButton?: boolean;
    dataTable: DataTable | undefined;
    sql?:string;
    kdbSql?: string;
    eventId?: number;
}

export interface DataTableDetails {
    eventId: number;
    headers: string[];
    rows: { [key: string]: string } [] | undefined;
}

export interface DataTable {
    eventId: number;
    headers: string[];
    rows: string[][];
    totalCount: number;
    actualCount: number;
}

export interface ChatResponse {
    message: string | undefined;
    dataTable: DataTableResponse;
    groupId: number;
    sql:string;
    kdbSql: string;
    eventId?: number;
}

export interface UserInfo {
    name: string;
    domains: UserDomain[];
}

export interface UserDomain {
    id: number;
    name: string;
}

export const getBasicMessage = (): ChatBubble => {
    return {
        type: "bot",
        text: '',
        timestamp: new Date,
        dataTable: undefined,
        withNewChatButton: true
    } as ChatBubble;
}
export const lotDomainsWelcomeText: string = 'Welcome to AIden! \n Please select a domain to get started, so I can provide the most relevant assistance.'
// text between ** ** is rendered in bold by ChatBubbleComponent
export const oneDomainWelcomeText = (domain: string) => (`Welcome to AIden! \n You’re currently in the **${domain}** domain. How can I assist you today?`);
