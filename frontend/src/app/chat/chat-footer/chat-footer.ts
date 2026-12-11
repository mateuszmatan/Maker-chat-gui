import {AfterViewInit, Component} from '@angular/core';
import {UserService} from "../../services/user-service";
import {BehaviorSubject, combineLatest} from "rxjs";
import {AsyncPipe} from "@angular/common";
import {HeaderFooterService} from "../../services/header-footer.service";
import {NotificationService} from "../../services/notification-service";

declare var dceFooterVM: any;

@Component({
    selector: 'app-chat-footer',
    imports: [
        AsyncPipe
    ],
    templateUrl: './chat-footer.html',
    styleUrl: './chat-footer.css',
})
export class ChatFooter implements AfterViewInit {
    shouldShowInfuseFooter$: BehaviorSubject<boolean> = new BehaviorSubject(true);
    hostApplication: string = 'AIDen';

    constructor(private notificationService: NotificationService,
                private headerAndFooterService: HeaderFooterService) {
    }

    ngAfterViewInit(): void {
        this.headerAndFooterService.loadFooter()
            .then(() => {
                console.log("Footer Loaded");
                if (dceFooterVM) {
                    dceFooterVM.configure({
                        hostApplication: this.hostApplication,
                        headerElemId: 'dce-common-footer',
                    });
                    dceFooterVM.start();
                }
            })
            .catch((err) => {
                console.error('Header not loaded', err)
                this.shouldShowInfuseFooter$.next(false);
            });
    }


}
