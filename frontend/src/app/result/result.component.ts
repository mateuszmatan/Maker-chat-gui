import { CommonModule } from '@angular/common';
import { Component, HostListener, Input, OnChanges, SimpleChanges } from '@angular/core';
import { ExportService, DataTable } from '../services/export.service';
import {OverlayModule} from '@angular/cdk/overlay';
import {NotificationService} from "../services/notification-service";
import {V6OtherComponentsModule} from "@v6/v6-other-components";

type SortDir = 'asc' | 'desc';

type RowWithIdx = { values: any[]; idx: number };
@Component({
  selector: 'app-result',
  standalone: true,
    imports: [CommonModule, V6OtherComponentsModule],
  templateUrl: './result.component.html',
  styleUrls: ['./result.component.css']
})
export class ResultComponent implements OnChanges {
  @Input() result?: DataTable;

  /** Optional: control filename base for CSV/XLSX (no extension). */
  @Input() csvFilename = 'export';

  /** Optional: delimiter for CSV. */
  @Input() csvDelimiter: ',' | ';' = ',';

  @Input({required: true}) eventId: number = 0

  // Sorting state
  sortedRows: RowWithIdx[] = [];
  sortCol = -1;
  sortDir: SortDir = 'asc';

  // Bottom menu state
  menuOpen = false;
  menuId = `menu-${crypto.randomUUID()}`;

  // Export state
  isExporting = false;

  constructor(private exportService: ExportService, private notificationService: NotificationService) {}

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['result']) {
      this.resetSort();
      this.closeMenu();
    }
  }

  get hasData(): boolean {
    return !!this.result?.headers?.length && !!this.result?.rows?.length;
  }

  private resetSort(): void {
    const baseRows = this.result?.rows ?? [];
    // Keep original index for stable sorting
    this.sortedRows = baseRows.map((r, i) => ({ values: [...r], idx: i }));
    this.sortCol = -1;
    this.sortDir = 'asc';
  }

  headerClicked(col: number): void {
    if (!this.hasData) return;

    if (this.sortCol === col) {
      this.sortDir = this.sortDir === 'asc' ? 'desc' : 'asc';
    } else {
      this.sortCol = col;
      this.sortDir = 'asc';
    }
    this.applySort();
  }

  private applySort(): void {
    const col = this.sortCol;
    if (col < 0) return; // no-op if no column selected
    const dir = this.sortDir === 'asc' ? 1 : -1;

    this.sortedRows.sort((a, b) => {
      const r = this.compare(a.values[col], b.values[col]);
      if (r !== 0) return r * dir;
      // Stable: fallback to original index
      return a.idx - b.idx;
    });
  }

  private compare(a: any, b: any): number {
    // null/undefined last
    if (a == null && b == null) return 0;
    if (a == null) return 1;
    if (b == null) return -1;

    // Numbers (accept "1,234.56")
    const an = typeof a === 'number' ? a : parseFloat(String(a).replace(/,/g, ''));
    const bn = typeof b === 'number' ? b : parseFloat(String(b).replace(/,/g, ''));
    const aNum = !Number.isNaN(an);
    const bNum = !Number.isNaN(bn);
    if (aNum && bNum) return an - bn;

    // Dates
    const ad = Date.parse(String(a));
    const bd = Date.parse(String(b));
    const aDate = !Number.isNaN(ad);
    const bDate = !Number.isNaN(bd);
    if (aDate && bDate) return ad - bd;

    // Strings (case-insensitive, natural)
    return String(a).localeCompare(String(b), undefined, {
      sensitivity: 'base',
      numeric: true
    });
  }

  trackByIdx = (_: number, row: RowWithIdx) => row.idx;

  // ---- Bottom menu actions ----
  toggleMenu(ev: MouseEvent): void {
    ev.stopPropagation();
    this.menuOpen = !this.menuOpen;
  }

  closeMenu(): void {
    this.menuOpen = false;
  }

  @HostListener('document:click')
  onDocumentClick(): void {
    if (this.menuOpen) this.closeMenu();
  }

  // CSV menu action
  onExportCsvClicked(): void {
    this.exportCsv();
    this.closeMenu();
  }

  // XLSX menu action
  onExportXlsxClicked(): void {
    this.exportXlsx();
    this.closeMenu();
  }

  // ------------------------
  // CSV export via ExportService
  // ------------------------

  private exportCsv(): void {
    if (!this.hasData || !this.result) return;

    this.isExporting = true;

    this.exportService.exportCsv(this.eventId).subscribe({
      next: (res) => {
        const blob = res.body!;
        // Try to extract filename from headers; fallback to base + timestamp
        const cd = res.headers.get('Content-Disposition') || '';
        const match = /filename\*?=(?:UTF-8'')?["']?([^"';]+)["']?/i.exec(cd);
        const fallback = `${this.safeFileBase(this.csvFilename)}-${this.timeStamp()}.csv`;
        const filename = (match?.[1] ?? fallback).trim();

        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = filename;
        document.body.appendChild(a);
        a.click();
        a.remove();
        setTimeout(() => URL.revokeObjectURL(url), 0);

        this.isExporting = false;
      },
      error: (err) => {
        console.error('CSV export failed', err);
        // reset the flag, otherwise the loader overlay stays on screen and the UI looks frozen
        this.isExporting = false;
        this.notificationService.notifyError('CSV export failed', 'Could not export the data. Please try again.');
      },
      complete: () => {
        this.isExporting = false;
      }
    });
  }



  // ------------------------
  // XLSX export via ExportService
  // ------------------------

  private exportXlsx(): void {
    if (!this.hasData || !this.result) return;

    this.isExporting = true;

    this.exportService.exportXlsx(this.eventId).subscribe({
      next: (res) => {
        const blob = res.body!;
        // Try to extract filename from headers; fallback to base + timestamp
        const cd = res.headers.get('Content-Disposition') || '';
        const match = /filename\*?=(?:UTF-8'')?["']?([^"';]+)["']?/i.exec(cd);
        const fallback = `${this.safeFileBase(this.csvFilename)}-${this.timeStamp()}.xlsx`;
        const filename = (match?.[1] ?? fallback).trim();

        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = filename;
        document.body.appendChild(a);
        a.click();
        a.remove();
        setTimeout(() => URL.revokeObjectURL(url), 0);

        this.isExporting = false;
      },
      error: (err) => {
        console.error('XLSX export failed', err);
        // reset the flag, otherwise the loader overlay stays on screen and the UI looks frozen
        this.isExporting = false;
        this.notificationService.notifyError('XLSX export failed', 'Could not export the data. Please try again.');
      },
      complete: () => {
        this.isExporting = false;
      }
    });
  }

  // ------------------------
  // Shared helpers
  // ------------------------

  private timeStamp(): string {
    const d = new Date();
    const pad = (n: number) => String(n).padStart(2, '0');
    return `${d.getFullYear()}${pad(d.getMonth() + 1)}${pad(d.getDate())}-${pad(d.getHours())}${pad(d.getMinutes())}${pad(d.getSeconds())}`;
  }

  
  private safeFileBase(name: string): string {
    let s = (name || "export")
      .replace(/[^\w-]+/g, "_")
      .replace(/_+/g, "_");

    while (s.startsWith("_")) s = s.slice(1);
    while (s.endsWith("_")) s = s.slice(0, -1);
    return s || "export";
  }
   
}
