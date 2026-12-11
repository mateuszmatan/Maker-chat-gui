import { HttpClient, HttpParams, HttpResponse } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export interface DataTable {
  headers: string[];
  rows: unknown[][];
}

@Injectable({ providedIn: 'root' })
export class ExportService {

  constructor(private http: HttpClient) {}

    exportCsv(eventId: number): Observable<HttpResponse<Blob>> {
      return this.http.get(`/api/export/csv/${eventId}`, {
          observe: 'response' as const,
          responseType: 'blob' as const
      });
    }

    exportXlsx(eventId: number): Observable<HttpResponse<Blob>>{
        return this.http.get(`/api/export/xlsx/${eventId}`, {
            observe: 'response' as const,
            responseType: 'blob' as const
        });
    }

}