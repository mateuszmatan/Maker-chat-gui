import {AsyncPipe, NgTemplateOutlet} from '@angular/common';
import {Component, input, NO_ERRORS_SCHEMA, TemplateRef} from '@angular/core';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {By} from '@angular/platform-browser';
import {BehaviorSubject} from 'rxjs';
import {Conversation, UserDomain, UserInfo} from '../../model/chat-history-model';
import {ChatService} from '../../services/chat.service';
import {UserService} from '../../services/user-service';
import {DomainPicker} from './domain-picker';

@Component({
    selector: 'v6-pop-over',
    imports: [NgTemplateOutlet],
    template: `
        <ng-container [ngTemplateOutlet]="buttonTemplateRef() ?? null"/>
        <ng-container [ngTemplateOutlet]="contentTemplateRef() ?? null"/>
        <ng-container [ngTemplateOutlet]="customFooter() ?? null"/>`,
})
class PopOverDouble {
    buttonTemplateRef = input<TemplateRef<unknown>>();
    contentTemplateRef = input<TemplateRef<unknown>>();
    customFooter = input<TemplateRef<unknown>>();
    header = input('');
    disabled = input(false);
    removeContentWhenClosed = input(true);
    close = jasmine.createSpy('close');
}

describe('DomainPicker', () => {
    let fixture: ComponentFixture<DomainPicker>;
    let page: HTMLElement;
    let userData$: BehaviorSubject<UserInfo>;
    let conversation$: BehaviorSubject<Conversation>;
    let isChatLoading$: BehaviorSubject<boolean>;

    const fx: UserDomain = {id: 2, name: 'Foreign Exchange'};
    const fa: UserDomain = {id: 3, name: 'Fund Accounting'};
    const start = (domains: UserDomain[], conversation: Partial<Conversation> = {}): void => {
        userData$ = new BehaviorSubject<UserInfo>({name: 'ANN', domains});
        conversation$ = new BehaviorSubject<Conversation>({groupId: undefined, conversationDomain: undefined, actualMessages: [], ...conversation});
        isChatLoading$ = new BehaviorSubject(false);
        TestBed.configureTestingModule({
            providers: [
                {provide: UserService, useValue: {userData$}},
                {provide: ChatService, useValue: {conversation$, isChatLoading$}},
            ],
        }).overrideComponent(DomainPicker, {set: {imports: [AsyncPipe, PopOverDouble], schemas: [NO_ERRORS_SCHEMA]}});
        fixture = TestBed.createComponent(DomainPicker);
        fixture.detectChanges();
        page = fixture.nativeElement;
    };
    const popOver = (): PopOverDouble => fixture.debugElement.query(By.directive(PopOverDouble)).componentInstance;
    const select = (item: { id: number; title: string }): void => {
        fixture.debugElement.query(By.css('v6-single-select')).triggerEventHandler('selectedItemChange', item);
        fixture.detectChanges();
    };
    const selectedDomain = () => conversation$.getValue().conversationDomain;

    it('offers the domains of a user who has several', () => {
        start([fx, fa]);

        const list = page.querySelector('v6-single-select') as unknown as { items: unknown[] };
        expect(list.items).toEqual([{id: 2, title: 'Foreign Exchange'}, {id: 3, title: 'Fund Accounting'}]);
        expect(page.querySelector('.btn-filter')?.textContent).toBe('Select domain');
        expect(popOver().header()).toBe('Select domain');
        expect(popOver().disabled()).toBeFalse();
    });

    it('starts the conversation in the picked domain and closes the list', () => {
        start([fx, fa]);

        select({id: 3, title: 'Fund Accounting'});

        expect(selectedDomain()).toEqual(fa);
        expect(page.querySelector('.btn-filter')?.textContent).toBe('Your domains is Fund Accounting');
        expect(popOver().header()).toBe('Selected Fund Accounting');
        expect(popOver().close).toHaveBeenCalledTimes(1);
    });

    it('closes the list without picking a domain', () => {
        start([fx, fa]);

        (page.querySelector('.btn-secondary') as HTMLButtonElement).click();

        expect(popOver().close).toHaveBeenCalledTimes(1);
        expect(selectedDomain()).toBeUndefined();
    });

    it('locks the domain of a chat opened from the history', () => {
        start([fx, fa], {groupId: 9, conversationDomain: fa});

        expect(popOver().disabled()).toBeTrue();
        expect(page.querySelector('.btn-filter')?.textContent).toBe('Your domains is Fund Accounting');
    });

    it('locks the list while an answer is being loaded', () => {
        start([fx, fa]);

        isChatLoading$.next(true);
        fixture.detectChanges();

        expect(popOver().disabled()).toBeTrue();
    });

    it('unlocks the list again when a new chat is started', () => {
        start([fx, fa], {groupId: 9, conversationDomain: fa});

        conversation$.next({groupId: undefined, conversationDomain: undefined, actualMessages: []});
        fixture.detectChanges();

        expect(popOver().disabled()).toBeFalse();
        expect(page.querySelector('.btn-filter')?.textContent).toBe('Select domain');
    });

    it('selects the only domain of a user automatically and shows no list', () => {
        start([fx]);

        expect(selectedDomain()).toEqual(fx);
        expect(fixture.componentInstance.isDropdownDisabled).toBeTrue();
        expect(page.querySelector('v6-pop-over')).toBeNull();
    });

    it('ignores a selection that carries no domain', () => {
        start([fx, fa]);

        fixture.componentInstance.pickDomain();

        expect(selectedDomain()).toBeUndefined();
    });
});
