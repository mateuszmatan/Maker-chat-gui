import {AfterViewInit, Component, computed, effect, OnInit, signal, viewChild} from '@angular/core';
import {V6OtherComponentsModule, V6PopOverComponent, V6SingleSelectListItem} from '@v6/v6-other-components';
import {UserService} from "../../services/user-service";
import {Conversation, UserDomain, UserInfo} from "../../model/chat-history-model";
import {map} from "rxjs/operators";
import {BehaviorSubject} from "rxjs";
import {AsyncPipe} from "@angular/common";
import {ChatService} from "../../services/chat.service";

const NO_DOMAIN = undefined as unknown as V6SingleSelectListItem;

@Component({
    selector: 'app-domain-picker',
    imports: [
        V6OtherComponentsModule,
        AsyncPipe
    ],
    templateUrl: './domain-picker.html',
    styleUrl: './domain-picker.css',
})
export class DomainPicker implements OnInit {
    domainList$: BehaviorSubject<V6SingleSelectListItem[]> = new BehaviorSubject([] as V6SingleSelectListItem[]);
    isDropdownDisabled: boolean = false;
    singleSelectPopover = viewChild<V6PopOverComponent>('singleSelectPopover');
    domainItem = signal<V6SingleSelectListItem>(NO_DOMAIN);
    domainButtonText = computed(() => !!this.domainItem() ? `Your domain is ${this.domainItem().title}` : 'Select domain');
    domainHeaderText = computed(() => !!this.domainItem() ? `Selected ${this.domainItem().title}` : 'Select domain');

    constructor(protected userService: UserService, protected chatService: ChatService) {
    }

    ngOnInit(): void {
        this.userService.userData$.pipe(
            map((userInfo: UserInfo) => {
                return userInfo.domains.map(domain => {
                    return {id: domain.id, title: domain.name} as V6SingleSelectListItem
                })
            })
        ).subscribe(adjustedDomains => {
            this.domainList$.next(adjustedDomains);
            const actualDomains = this.userService.userData$.getValue().domains;
            if (actualDomains.length === 1) {
                this.chatService.conversation$.next({
                    ...this.chatService.conversation$.getValue(),
                    conversationDomain: {
                        id: actualDomains[0].id,
                        name: actualDomains[0].name,
                    } as UserDomain
                });
            }
        });

        this.chatService.conversation$.subscribe((conversation: Conversation) => {
            const actualDomain = conversation.conversationDomain;
            if (!actualDomain) {
                this.domainItem.set(NO_DOMAIN);
                this.isDropdownDisabled = false;
            } else {
                this.domainItem.set({id: actualDomain.id, title: actualDomain.name});
                const actualConversation = this.chatService.conversation$.getValue();
                const isHistoricalConversation: boolean = (actualConversation.conversationDomain != undefined && actualConversation.groupId != undefined);
                const isNewConversationWithOnlyOneDomain = actualConversation.conversationDomain != undefined &&
                    this.userService.userData$.getValue().domains.length === 1
                    && actualConversation.groupId == undefined;

                if (isHistoricalConversation) {
                    this.isDropdownDisabled = true;
                } else if (isNewConversationWithOnlyOneDomain) {
                    this.isDropdownDisabled = true;
                }
            }
        });
    }

    pickDomain = () => {
        const pickedDomain = this.domainItem();
        if (pickedDomain) {
            const conversation = this.chatService.conversation$.getValue();
            conversation.conversationDomain = {id: pickedDomain.id as number, name: pickedDomain.title as string};
            this.chatService.conversation$.next(conversation);
            this.singleSelectPopover()?.close();
        }
    }

    closePopover(): void {
        this.singleSelectPopover()?.close();
    }
}
