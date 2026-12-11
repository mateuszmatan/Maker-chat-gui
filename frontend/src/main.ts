import {provideHttpClient} from '@angular/common/http';
import {bootstrapApplication} from '@angular/platform-browser';
import {provideAnimations} from '@angular/platform-browser/animations';
import {provideRouter} from '@angular/router';
import {provideAngularSvgIcon} from 'angular-svg-icon';
import {AppComponent} from './app/app.component';
import {routes} from './app/app.routes';

bootstrapApplication(AppComponent, {
    providers: [
        provideRouter(routes),
        provideAngularSvgIcon(),
        provideAnimations(),
        provideHttpClient()
    ]
}).catch(err => console.error(err));
