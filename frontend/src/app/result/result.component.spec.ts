import {HttpHeaders, HttpResponse} from '@angular/common/http';
import {NO_ERRORS_SCHEMA} from '@angular/core';
import {CommonModule} from '@angular/common';
import {ComponentFixture, fakeAsync, TestBed, tick} from '@angular/core/testing';
import {of, throwError} from 'rxjs';
import {DataTable, ExportService} from '../services/export.service';
import {NotificationService} from '../services/notification-service';
import {ResultComponent} from './result.component';

describe('ResultComponent', () => {
    let fixture: ComponentFixture<ResultComponent>;
    let component: ResultComponent;
    let page: HTMLElement;
    let exportService: jasmine.SpyObj<ExportService>;
    let notifications: jasmine.SpyObj<NotificationService>;

    const scores: DataTable = {
        headers: ['Name', 'Score', 'Day'],
        rows: [['Charlie', '10', '2026-03-01'], ['alice', '1,200', '2026-01-15'], ['Bob', null, '2026-02-01']],
    };

    const show = (result: DataTable | undefined): void => {
        fixture.componentRef.setInput('result', result);
        fixture.detectChanges();
    };
    const column = (index: number): string[] =>
        Array.from(page.querySelectorAll('tbody tr')).map(row => row.querySelectorAll('td')[index].textContent?.trim() ?? '');
    const header = (index: number): HTMLElement => page.querySelectorAll<HTMLElement>('thead th')[index];
    const fileAnswer = (contentDisposition?: string): HttpResponse<Blob> => new HttpResponse({
        body: new Blob(['a,b']),
        headers: contentDisposition ? new HttpHeaders({'Content-Disposition': contentDisposition}) : new HttpHeaders(),
    });

    beforeEach(() => {
        exportService = jasmine.createSpyObj<ExportService>('ExportService', ['exportCsv', 'exportXlsx']);
        notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['notifyError']);
        TestBed.configureTestingModule({
            providers: [{provide: ExportService, useValue: exportService}, {provide: NotificationService, useValue: notifications}],
        }).overrideComponent(ResultComponent, {set: {imports: [CommonModule], schemas: [NO_ERRORS_SCHEMA]}});
        fixture = TestBed.createComponent(ResultComponent);
        component = fixture.componentInstance;
        fixture.componentRef.setInput('eventId', 71);
        fixture.detectChanges();
        page = fixture.nativeElement;
    });

    it('renders nothing without data', () => {
        expect(component.hasData).toBeFalse();
        expect(page.querySelector('table')).toBeNull();

        show({headers: [], rows: []});
        expect(page.querySelector('table')).toBeNull();
    });

    it('renders headers and rows in the received order', () => {
        show(scores);

        expect(Array.from(page.querySelectorAll('thead th')).map(cell => cell.textContent?.trim())).toEqual(['Name', 'Score', 'Day']);
        expect(column(0)).toEqual(['Charlie', 'alice', 'Bob']);
        expect(component.hasData).toBeTrue();
    });

    it('sorts text without regard to case and reverses on the second click', () => {
        show(scores);

        header(0).click();
        fixture.detectChanges();
        expect(column(0)).toEqual(['alice', 'Bob', 'Charlie']);
        expect(header(0).getAttribute('aria-sort')).toBe('ascending');

        header(0).click();
        fixture.detectChanges();
        expect(column(0)).toEqual(['Charlie', 'Bob', 'alice']);
        expect(header(0).getAttribute('aria-sort')).toBe('descending');
    });

    it('sorts numbers by value with missing values last, and dates by time', () => {
        show(scores);

        header(1).click();
        fixture.detectChanges();
        expect(column(0)).toEqual(['Charlie', 'alice', 'Bob']);

        header(2).dispatchEvent(new KeyboardEvent('keydown', {key: 'Enter'}));
        fixture.detectChanges();
        expect(column(0)).toEqual(['alice', 'Bob', 'Charlie']);
    });

    it('forgets the sorting when a new result arrives', () => {
        show(scores);
        header(0).click();

        show({headers: ['Name'], rows: [['Zed'], ['Amy']]});

        expect(component.sortCol).toBe(-1);
        expect(column(0)).toEqual(['Zed', 'Amy']);
    });

    it('opens the export menu and closes it on a click elsewhere', () => {
        show(scores);

        page.querySelector<HTMLButtonElement>('.kebab-btn')?.click();
        fixture.detectChanges();
        expect(page.querySelectorAll('.action-menu .menu-item').length).toBe(2);

        document.dispatchEvent(new MouseEvent('click'));
        fixture.detectChanges();
        expect(page.querySelector('.action-menu')).toBeNull();
    });

    it('downloads the CSV export under the file name given by the backend', fakeAsync(() => {
        exportService.exportCsv.and.returnValue(of(fileAnswer('attachment; filename="fx-volume.csv"')));
        const createUrl = spyOn(URL, 'createObjectURL').and.returnValue('blob:export');
        const revokeUrl = spyOn(URL, 'revokeObjectURL');
        const clickedLinks: HTMLAnchorElement[] = [];
        spyOn(HTMLAnchorElement.prototype, 'click').and.callFake(function (this: HTMLAnchorElement) {
            clickedLinks.push(this);
        });
        show(scores);

        component.onExportCsvClicked();
        tick();

        expect(exportService.exportCsv).toHaveBeenCalledOnceWith(71);
        expect(createUrl).toHaveBeenCalled();
        expect(clickedLinks[0].download).toBe('fx-volume.csv');
        expect(revokeUrl).toHaveBeenCalledWith('blob:export');
        expect(component.isExporting).toBeFalse();
        expect(component.menuOpen).toBeFalse();
    }));

    it('names the XLSX export after the table and the time when the backend gives no name', fakeAsync(() => {
        exportService.exportXlsx.and.returnValue(of(fileAnswer()));
        spyOn(URL, 'createObjectURL').and.returnValue('blob:export');
        spyOn(URL, 'revokeObjectURL');
        const clickedLinks: HTMLAnchorElement[] = [];
        spyOn(HTMLAnchorElement.prototype, 'click').and.callFake(function (this: HTMLAnchorElement) {
            clickedLinks.push(this);
        });
        component.csvFilename = ' fx volume / 2026 ';
        show(scores);

        component.onExportXlsxClicked();
        tick();

        expect(exportService.exportXlsx).toHaveBeenCalledOnceWith(71);
        expect(clickedLinks[0].download).toMatch(/^fx_volume_2026-\d{8}-\d{6}\.xlsx$/);
    }));

    it('reports a failed export and releases the table', () => {
        exportService.exportCsv.and.returnValue(throwError(() => new Error('offline')));
        exportService.exportXlsx.and.returnValue(throwError(() => new Error('offline')));
        spyOn(console, 'error');
        show(scores);

        component.onExportCsvClicked();
        component.onExportXlsxClicked();

        expect(notifications.notifyError).toHaveBeenCalledWith('CSV export failed', 'Could not export the data. Please try again.');
        expect(notifications.notifyError).toHaveBeenCalledWith('XLSX export failed', 'Could not export the data. Please try again.');
        expect(component.isExporting).toBeFalse();
    });

    it('does not export an empty result', () => {
        component.onExportCsvClicked();
        component.onExportXlsxClicked();

        expect(exportService.exportCsv).not.toHaveBeenCalled();
        expect(exportService.exportXlsx).not.toHaveBeenCalled();
    });
});
