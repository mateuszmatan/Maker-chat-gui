import {Injectable, OnInit} from '@angular/core';
import {HttpClient} from "@angular/common/http";
import {BehaviorSubject, Observable} from "rxjs";
import {NotificationService} from "./notification-service";
import {UserInfo} from "../model/chat-history-model";
import {ChatService} from "./chat.service";

@Injectable({
    providedIn: 'root',
})
export class UserService {

    userData$: BehaviorSubject<UserInfo> = new BehaviorSubject({
        name: "#BLANK",
        domains: [],
    } as UserInfo);

    constructor(private httpClient: HttpClient,
                private notificationService: NotificationService) {
        this.init();
    }

    init(): void {
        this.httpClient.get<UserInfo>("/api/user/info")
            .subscribe({
                next: (data) => {
                    this.userData$.next(data)
                }, error: (err) => {
                    console.log(err);
                    this.notificationService.notifyError("User Info Error", "Unknown error occurred during fetching user data");
                }
            });
    }
}
