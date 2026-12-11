import { bootstrapApplication } from '@angular/platform-browser';
import { provideRouter, Routes } from '@angular/router';
import { provideAnimations } from '@angular/platform-browser/animations';
import { provideHttpClient } from '@angular/common/http';
import { provideAngularSvgIcon } from 'angular-svg-icon';
import { AppComponent } from './app/app.component';
import { ChatComponent } from './app/chat/chat.component';
import { ResultComponent } from './app/result/result.component';
import {DOCUMENT, inject, provideAppInitializer} from "@angular/core";
import {HeaderFooterService} from "./app/services/header-footer.service";

const routes: Routes = [
    { path: '', component: ChatComponent },
    { path: 'result', component: ResultComponent }
];

bootstrapApplication(AppComponent, {
    providers: [
        provideRouter(routes),
        provideAngularSvgIcon(),
        provideAnimations(),
        provideHttpClient()
    ]
}, ).catch(err => console.error(err));