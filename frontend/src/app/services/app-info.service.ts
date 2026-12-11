import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, of } from 'rxjs';
import { map, shareReplay, catchError } from 'rxjs/operators';
import {NotificationService} from "./notification-service";

type ActuatorInfo = { build?: { version?: string } };

@Injectable({ providedIn: 'root' })
export class AppInfoService {
  /** Public observable for consumers */
  appVersion$!: Observable<string>;

  constructor(private http: HttpClient, private notificationService: NotificationService) {
    this.appVersion$ = this.http.get<ActuatorInfo>('/actuator/info').pipe(
      map(info => info.build?.version ?? '0.0.0'),
      catchError(err => {
          this.notificationService.notifyError("Application info error", "System was not able to load application version.")
        console.error('[AppInfo] /actuator/info failed', err);
        return of('0.0.0'); // safe fallback
      }),
      // cache the single HTTP call and replay to all subscribers
      shareReplay({ bufferSize: 1, refCount: false })
    );
  }
}