import {provideHttpClient} from '@angular/common/http';
import {HttpTestingController, provideHttpClientTesting} from '@angular/common/http/testing';
import {TestBed} from '@angular/core/testing';
import {ExportService} from './export.service';

describe('ExportService', () => {
    let service: ExportService;
    let http: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({providers: [provideHttpClient(), provideHttpClientTesting()]});
        service = TestBed.inject(ExportService);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    const downloads = [
        {format: 'CSV', url: '/api/export/csv/71', download: () => service.exportCsv(71)},
        {format: 'XLSX', url: '/api/export/xlsx/71', download: () => service.exportXlsx(71)},
    ];

    downloads.forEach(({format, url, download}) => {
        it(`downloads the ${format} export of an event as a file with its response headers`, () => {
            const file = new Blob(['pair,trades'], {type: 'text/plain'});
            let received: Blob | null = null;
            let fileName: string | null = null;

            download().subscribe(response => {
                received = response.body;
                fileName = response.headers.get('Content-Disposition');
            });
            const request = http.expectOne(url);
            request.flush(file, {headers: {'Content-Disposition': 'attachment; filename="export.dat"'}});

            expect(request.request.method).toBe('GET');
            expect(request.request.responseType).toBe('blob');
            expect(received as Blob | null).toBe(file);
            expect(fileName as string | null).toBe('attachment; filename="export.dat"');
        });
    });
});
