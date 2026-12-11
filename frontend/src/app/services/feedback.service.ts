import { Injectable } from '@angular/core';
import { HttpClient, HttpResponse } from '@angular/common/http';
import { Observable } from 'rxjs';
export interface FeedbackIssueReason {
    reasonId: number;
    reasonName: string;
}
export interface FeedbackRequest {
    eventId: number;
    isPositive: boolean;
    issueReasonId?: number;   // omitted/undefined for positive
    comment?: string;          // optional
}
@Injectable({ providedIn: 'root' })
export class FeedbackService {
    constructor(private http: HttpClient) {}
    getReasons(): Observable<FeedbackIssueReason[]> {
        return this.http.get<FeedbackIssueReason[]>('/api/feedback/reasons');
    }
    submitFeedback(request: FeedbackRequest): Observable<HttpResponse<string>> {
        return this.http.post('/api/feedback', request, {
            observe: 'response' as const,
            responseType: 'text' as const
        });
    }
}