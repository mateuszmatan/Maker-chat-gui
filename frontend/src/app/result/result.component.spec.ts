import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { By } from '@angular/platform-browser';

import { ResultComponent, DataTable } from './result.component';

describe('ResultComponent (standalone)', () => {
  let fixture: ComponentFixture<ResultComponent>;
  let component: ResultComponent;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ResultComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(ResultComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  function getTable() {
    return fixture.debugElement.query(By.css('table.chat-table'));
  }

  function getHeaderCells() {
    return fixture.debugElement.queryAll(By.css('thead th'));
  }

  function getBodyRows() {
    return fixture.debugElement.queryAll(By.css('tbody tr'));
  }

  function rowText(rowDe: any): string[] {
    return rowDe
      .queryAll(By.css('td'))
      .map((c: any) => (c.nativeElement as HTMLElement).textContent!.trim());
  }

  function getKebabBtn() {
    return fixture.debugElement.query(By.css('.kebab-btn'))?.nativeElement as HTMLButtonElement | null;
  }

  function getActionMenu() {
    return fixture.debugElement.query(By.css('.action-menu'))?.nativeElement as HTMLElement | null;
  }

  function getExportMenuItem() {
    return fixture.debugElement.query(By.css('.action-menu .menu-item'))?.nativeElement as HTMLButtonElement | null;
  }

  afterEach(() => {
    // Ensure any installed clock is uninstalled per spec
    try {
      jasmine.clock().uninstall();
    } catch {}
  });

  

  it('should create and have no data by default', () => {
    expect(component).toBeTruthy();
    expect(component.hasData).toBeFalse();
    expect(component.sortedRows.length).toBe(0);
    expect(getTable()).toBeNull();
  });

  it('should not render a table when result is null/undefined', () => {
    component.result = null!;
    fixture.detectChanges();
    expect(component.hasData).toBeFalse();
    expect(getTable()).toBeNull();

    component.result = undefined;
    fixture.detectChanges();
    expect(component.hasData).toBeFalse();
    expect(getTable()).toBeNull();
  });

  it('should render table headers and rows', () => {
    const data: DataTable = {
      headers: ['A', 'B'],
      rows: [
        ['1', '2'],
        ['3', '4'],
      ],
    };

    component.result = data;
    fixture.detectChanges();

    const th = getHeaderCells();
    expect(th.length).toBe(2);
    expect(th[0].nativeElement.textContent.trim()).toContain('A');
    expect(th[1].nativeElement.textContent.trim()).toContain('B');

    const rows = getBodyRows();
    expect(rows.length).toBe(2);
    expect(rowText(rows[0])).toEqual(['1', '2']);
    expect(rowText(rows[1])).toEqual(['3', '4']);
  });

  it('should sort ascending then descending when clicking a header', () => {
    const data: DataTable = {
      headers: ['Name', 'Score'],
      rows: [
        ['Charlie', '10'],
        ['alice', '2'],
        ['Bob', '100'],
      ],
    };
    component.result = data;
    fixture.detectChanges();

    // Click first header ("Name") to sort ascending (case-insensitive, natural)
    let th = getHeaderCells();
    th[0].nativeElement.click();
    fixture.detectChanges();

    let rows = getBodyRows();
    // Ascending: alice, Bob, Charlie
    expect(rowText(rows[0])[0]).toBe('alice');
    expect(rowText(rows[1])[0]).toBe('Bob');
    expect(rowText(rows[2])[0]).toBe('Charlie');

    // aria-sort should indicate ascending on first column
    expect(th[0].nativeElement.getAttribute('aria-sort')).toBe('ascending');

    // Click again to toggle to descending
    th[0].nativeElement.click();
    fixture.detectChanges();

    rows = getBodyRows();
    // Descending: Charlie, Bob, alice
    expect(rowText(rows[0])[0]).toBe('Charlie');
    expect(rowText(rows[1])[0]).toBe('Bob');
    expect(rowText(rows[2])[0]).toBe('alice');

    // aria-sort should indicate descending
    th = getHeaderCells();
    expect(th[0].nativeElement.getAttribute('aria-sort')).toBe('descending');
  });

  it('should sort numbers numerically (including numeric strings)', () => {
    const data: DataTable = {
      headers: ['Item', 'Qty'],
      rows: [
        ['A', '1,200'],
        ['B', '12'],
        ['C', 300], // numeric
      ],
    };
    component.result = data;
    fixture.detectChanges();

    // Click "Qty" header to sort ascending
    const th = getHeaderCells();
    th[1].nativeElement.click();
    fixture.detectChanges();

    let rows = getBodyRows();
    // Asc: 12, 300, 1,200
    expect(rowText(rows[0])).toEqual(['B', '12']);
    expect(rowText(rows[1])).toEqual(['C', '300']);
    expect(rowText(rows[2])).toEqual(['A', '1,200']);

    // Click again to sort descending
    th[1].nativeElement.click();
    fixture.detectChanges();

    rows = getBodyRows();
    // Desc: 1,200, 300, 12
    expect(rowText(rows[0])).toEqual(['A', '1,200']);
    expect(rowText(rows[1])).toEqual(['C', '300']);
    expect(rowText(rows[2])).toEqual(['B', '12']);
  });

  it('should perform stable sort when values tie', () => {
    const data: DataTable = {
      headers: ['Key', 'Other', 'Id'],
      rows: [
        ['b', 'x', 'r1'],
        ['b', 'y', 'r2'],
        ['a', 'z', 'r3'],
      ],
    };
    component.result = data;
    fixture.detectChanges();

    // Click "Key" to sort ascending: 'a' first, then two 'b's in original order
    const th = getHeaderCells();
    th[0].nativeElement.click();
    fixture.detectChanges();

    const rows = getBodyRows();
    const idsInOrder = rows.map((r) => rowText(r)[2]);
    expect(idsInOrder).toEqual(['r3', 'r1', 'r2']); // r1 then r2 preserved (stable)
  });

  it('should reset view when setting result to null', () => {
    component.result = {
      headers: ['X'],
      rows: [['v']],
    };
    fixture.detectChanges();

    expect(component.hasData).toBeTrue();
    expect(getTable()).not.toBeNull();
    expect(component.sortedRows.length).toBe(1);

    component.result = null!;
    fixture.detectChanges();

    expect(component.hasData).toBeFalse();
    expect(getTable()).toBeNull();
    expect(component.sortedRows.length).toBe(0);
  })
  
    // ------------------------------------------------------------------
  // UI: Kebab presence, enable/disable, open/close, aria-expanded
  // ------------------------------------------------------------------

  it('should render kebab button disabled when no data', () => {
    // Default has no data
    fixture.detectChanges();
    const kebab = getKebabBtn();
    expect(kebab).toBeTruthy();
    expect(kebab!.disabled).toBeTrue();
    expect(getActionMenu()).toBeNull();
  });

  it('should enable kebab, open menu on click, and toggle aria-expanded', () => {
    component.result = {
      headers: ['A', 'B'],
      rows: [['1', '2']],
    };
    fixture.detectChanges();

    const kebab = getKebabBtn()!;
    expect(kebab.disabled).toBeFalse();
    expect(kebab.getAttribute('aria-expanded')).toBe('false');

    kebab.click();
    fixture.detectChanges();

    expect(getActionMenu()).not.toBeNull();
    expect(kebab.getAttribute('aria-expanded')).toBe('true');

    // Clicking outside should close (document click host listener)
    document.body.click();
    fixture.detectChanges();

    expect(getActionMenu()).toBeNull();
    expect(kebab.getAttribute('aria-expanded')).toBe('false');
  });

  it('should close the menu on Escape key', () => {
    component.result = {
      headers: ['A', 'B'],
      rows: [['1', '2']],
    };
    fixture.detectChanges();

    const kebab = getKebabBtn()!;
    kebab.click();
    fixture.detectChanges();

    const menu = getActionMenu()!;
    expect(menu).toBeTruthy();

    const ev = new KeyboardEvent('keydown', { key: 'Escape' });
    menu.dispatchEvent(ev);
    fixture.detectChanges();

    expect(getActionMenu()).toBeNull();
  });

  // ------------------------------------------------------------------
  // CSV export core behavior via menu (async to read Blob.text())
  // ------------------------------------------------------------------

  it('should export CSV with headers, BOM, CRLF, and download with timestamped filename', async () => {
    // Arrange sample data
    const data: DataTable = {
      headers: ['Name', 'Score'],
      rows: [
        ['Alice', '12'],
        ['Bob', '7'],
      ],
    };
    component.result = data;
    component.csvFilename = 'report';
    fixture.detectChanges();

    // Spy URL to capture blob and object URL
    let capturedBlob: Blob | null = null;
    const objectUrl = 'blob:mock-url';
    const createSpy = spyOn(window.URL, 'createObjectURL').and.callFake((obj: any) => {
      capturedBlob = obj as Blob;
      return objectUrl;
    });
    const revokeSpy = spyOn(window.URL, 'revokeObjectURL').and.stub();

    // Spy on document.createElement to trap anchor and watch click
    const realCreate = document.createElement.bind(document);
    const anchor = realCreate('a');
    const clickSpy = spyOn(anchor, 'click').and.stub();
    spyOn(document, 'createElement').and.callFake((tag: string) => {
      if (tag.toLowerCase() === 'a') {
        // Minimal anchor with setAttribute support
        return anchor;
      }
      return realCreate(tag);
    });

    // Act: open menu and click "Export CSV"
    const kebab = getKebabBtn()!;
    kebab.click();
    fixture.detectChanges();

    const exportBtn = getExportMenuItem()!;
    exportBtn.click();
    fixture.detectChanges();

    // Assert: anchor clicked and filename format correct
    expect(clickSpy).toHaveBeenCalled();
    const filename = (anchor as HTMLAnchorElement).getAttribute('download')!;
    expect(filename).toMatch(/^report-\d{8}-\d{6}\.csv$/);
    expect(createSpy).toHaveBeenCalled();
    expect(capturedBlob).toBeTruthy();
    expect(capturedBlob!.type).toContain('text/csv');

    // Read blob text to assert content
    const text = await capturedBlob!.text();
    // BOM present
    expect(text.charCodeAt(0)).toBe(0xFEFF);
    const withoutBOM = text.slice(1);

    // CRLF line endings
    expect(withoutBOM).toContain('\r\n');

    const lines = withoutBOM.split('\r\n');
    expect(lines[0]).toBe('Name,Score');
    expect(lines[1]).toBe('Alice,12');
    expect(lines[2]).toBe('Bob,7');

    // Menu should close after export
    expect(getActionMenu()).toBeNull();

    // We won't assert revoke here (uses setTimeout); see next test
    expect(revokeSpy).not.toHaveBeenCalled();
  });

  it('should revoke object URL after export (deferred)', fakeAsync(() => {
    component.result = {
      headers: ['H1'],
      rows: [['v1']],
    };
    fixture.detectChanges();

    const createSpy = spyOn(window.URL, 'createObjectURL').and.returnValue('blob:x');
    const revokeSpy = spyOn(window.URL, 'revokeObjectURL').and.stub();

    // Call export directly (no need to go through menu for this check)
    component.exportCsv();
    // Revoke happens in a setTimeout(0)
    tick(0);

    expect(createSpy).toHaveBeenCalled();
    expect(revokeSpy).toHaveBeenCalledWith('blob:x');
  }));

  // ------------------------------------------------------------------
  // Sorting affects export order
  // ------------------------------------------------------------------

  it('should export rows in the current sorted order', async () => {
    const data: DataTable = {
      headers: ['Name', 'Score'],
      rows: [
        ['Charlie', '10'],
        ['alice', '2'],
        ['Bob', '100'],
      ],
    };
    component.result = data;
    fixture.detectChanges();

    // Sort by Name ascending (alice, Bob, Charlie)
    const th = getHeaderCells();
    th[0].nativeElement.click();
    fixture.detectChanges();

    let capturedBlob: Blob | null = null;
    spyOn(window.URL, 'createObjectURL').and.callFake((obj: any) => {
      capturedBlob = obj as Blob;
      return 'blob:mock';
    });
    const realCreate = document.createElement.bind(document);
    const anchor = realCreate('a');
    spyOn(anchor, 'click').and.stub();
    spyOn(document, 'createElement').and.callFake((tag: string) => {
      return tag.toLowerCase() === 'a' ? anchor : realCreate(tag);
    });

    // Trigger export via menu
    const kebab = getKebabBtn()!;
    kebab.click();
    fixture.detectChanges();
    getExportMenuItem()!.click();
    fixture.detectChanges();

    const text = await capturedBlob!.text();
    const csv = text.slice(1); // strip BOM

    const lines = csv.split('\r\n');
    expect(lines[0]).toBe('Name,Score');
    // Order should match sorted view
    expect(lines[1]).toBe('alice,2');
    expect(lines[2]).toBe('Bob,100');
    expect(lines[3]).toBe('Charlie,10');
  });

  // ------------------------------------------------------------------
  // Delimiter and escaping
  // ------------------------------------------------------------------

  it('should support semicolon delimiter and quote fields with separators/newlines', async () => {
    const data: DataTable = {
      headers: ['Title', 'Notes'],
      rows: [
        ['Hello, World', 'line1\nline2'],
        ['Foo;Bar', ' plain '],
      ],
    };
    component.result = data;
    component.csvDelimiter = ';';
    fixture.detectChanges();

    let capturedBlob: Blob | null = null;
    spyOn(window.URL, 'createObjectURL').and.callFake((obj: any) => {
      capturedBlob = obj as Blob;
      return 'blob:mock';
    });
    const realCreate = document.createElement.bind(document);
    const anchor = realCreate('a');
    spyOn(anchor, 'click').and.stub();
    spyOn(document, 'createElement').and.callFake((tag: string) =>
      tag.toLowerCase() === 'a' ? anchor : realCreate(tag)
    );

    const kebab = getKebabBtn()!;
    kebab.click();
    fixture.detectChanges();
    getExportMenuItem()!.click();
    fixture.detectChanges();

    const text = await capturedBlob!.text();
    const csv = text.slice(1);

    const lines = csv.split('\r\n');
    // Header line uses semicolon
    expect(lines[0]).toBe('Title;Notes');
    // Fields with comma, semicolon, newline, or leading/trailing spaces are quoted and inner quotes doubled
    expect(lines[1]).toBe('"Hello, World";"line1\nline2"');
    expect(lines[2]).toBe('"Foo;Bar";" plain "');
  });

  // ------------------------------------------------------------------
  // Truncation to headers length
  // ------------------------------------------------------------------

  it('should truncate exported cells to headers length', async () => {
    const data: DataTable = {
      headers: ['A', 'B'],
      rows: [
        ['x', 'y', 'z'],     // extra cell
        ['1', '2', '3', '4'] // more extras
      ],
    };
    component.result = data;
    fixture.detectChanges();

    let capturedBlob: Blob | null = null;
    spyOn(window.URL, 'createObjectURL').and.callFake((obj: any) => {
      capturedBlob = obj as Blob;
      return 'blob:mock';
    });
    const realCreate = document.createElement.bind(document);
    const anchor = realCreate('a');
    spyOn(anchor, 'click').and.stub();
    spyOn(document, 'createElement').and.callFake((tag: string) =>
      tag.toLowerCase() === 'a' ? anchor : realCreate(tag)
    );

    // Export
    const kebab = getKebabBtn()!;
    kebab.click();
    fixture.detectChanges();
    getExportMenuItem()!.click();
    fixture.detectChanges();

    const text = await capturedBlob!.text();
    const csv = text.slice(1);
    const lines = csv.split('\r\n');

    expect(lines[0]).toBe('A,B');
    expect(lines[1]).toBe('x,y'); // 'z' dropped
    expect(lines[2]).toBe('1,2'); // '3','4' dropped
  });

});