import {HttpClient} from '@angular/common/http';
import {inject, Injectable} from '@angular/core';
import {Observable} from 'rxjs';
import {EventDetails, EventPage, EventQuery, ServiceStatus} from '../model/admin-model';
import {isoDate} from '../shared/format';

const API = '/api/gpm';

@Injectable({providedIn: 'root'})
export class GpmApiService {
    private readonly http = inject(HttpClient);

    events(query: EventQuery): Observable<EventPage> {
        return this.http.get<EventPage>(`${API}/events`, {
            params: {
                lanId: query.lanId.trim(),
                prompt: query.prompt.trim(),
                from: isoDate(query.from),
                to: isoDate(query.to),
                failedOnly: query.failedOnly,
                page: query.page,
                size: query.size,
                sort: query.sort,
                descending: query.descending,
            },
        });
    }

    details(eventId: number): Observable<EventDetails> {
        return this.http.get<EventDetails>(`${API}/events/${eventId}`);
    }

    services(): Observable<ServiceStatus[]> {
        return this.http.get<ServiceStatus[]>(`${API}/services`);
    }
}
