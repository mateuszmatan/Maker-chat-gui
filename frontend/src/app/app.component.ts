import {AfterViewInit, Component, DOCUMENT, inject} from '@angular/core';
import {RouterOutlet} from '@angular/router';
import {from, Observable} from 'rxjs';
import {AppInfoService} from './services/app-info.service';
import {ChatHeader} from "./chat/chat-header/chat-header";
import {ChatFooter} from "./chat/chat-footer/chat-footer";
import {HeaderFooterService} from "./services/header-footer.service";
import {SvgIconRegistryService} from 'angular-svg-icon';
import {v6RegisterIcons} from "@v6/v6-icons";

@Component({
    selector: 'app-root',
    standalone: true,
    imports: [RouterOutlet, ChatHeader, ChatFooter],
    templateUrl: './app.component.html',
    styleUrls: ['./app.component.css']
})
export class AppComponent {

    appVersion$: Observable<string>;

    constructor(private appInfo: AppInfoService, private iconReg: SvgIconRegistryService) {
        this.appVersion$ = this.appInfo.appVersion$;
        v6RegisterIcons(iconReg);
    }

}