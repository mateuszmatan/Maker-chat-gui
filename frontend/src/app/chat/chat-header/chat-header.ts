import {AfterViewInit, Component} from '@angular/core';
import {UserService} from "../../services/user-service";
import {AsyncPipe} from "@angular/common";
import {HeaderFooterService} from "../../services/header-footer.service";
import {BehaviorSubject, combineLatest, filter, take} from "rxjs";
import {NotificationService} from "../../services/notification-service";
import {UserInfo} from "../../model/chat-history-model";

declare var dceHeaderVM: any;

@Component({
    selector: 'app-chat-header',
    imports: [
        AsyncPipe
    ],
    templateUrl: './chat-header.html',
    styleUrl: './chat-header.css',
})
export class ChatHeader implements AfterViewInit {

    shouldShowInfuseHeader$: BehaviorSubject<boolean> = new BehaviorSubject(true);
    hostApplication: string = 'AIden';

    constructor(protected userService: UserService,
                private notificationService: NotificationService,
                private headerAndFooterService: HeaderFooterService) {
    }

    ngAfterViewInit(): void {
        this.userService.userData$.subscribe((userInfo: UserInfo) => {
            if (userInfo.name !== '#BLANK') {
                this.headerAndFooterService.loadHeader()
                    .then(() => {
                        if (dceHeaderVM) {
                            dceHeaderVM.configure({
                                hubName: this.hostApplication,
                                headerElemId: 'dce-common-header',
                                userName: userInfo.name,
                            });
                            dceHeaderVM.start();
                        }
                    })
                    .catch((err) => {
                        console.error('Header not loaded', err)
                        this.shouldShowInfuseHeader$.next(false);
                        //if error is undefined means header was not loaded on local development because of infuse CORS so no reason for misleading notification
                        if (err) {
                            this.notificationService.notifyError("User info error", "Error occurred when loading user info.")
                        }
                    });
            }
        });
    }
}
