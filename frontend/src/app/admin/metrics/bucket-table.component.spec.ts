import {ComponentFixture, TestBed} from '@angular/core/testing';
import {Bucket} from '../../model/admin-model';
import {BucketTableComponent} from './bucket-table.component';

describe('BucketTableComponent', () => {
    let fixture: ComponentFixture<BucketTableComponent>;
    let page: HTMLElement;

    const buckets: Bucket[] = [
        {key: '2', prompts: 40, failures: 10, failurePct: 25, p95Ms: 3660},
        {key: '3', prompts: 10, failures: 0, failurePct: 0, p95Ms: 420},
    ];

    const render = (rows: Bucket[]): void => {
        fixture = TestBed.createComponent(BucketTableComponent);
        fixture.componentRef.setInput('title', 'Prompts per domain');
        fixture.componentRef.setInput('keyLabel', 'Domain');
        fixture.componentRef.setInput('buckets', rows);
        fixture.componentRef.setInput('keyNames', {'2': 'Foreign Exchange'});
        fixture.detectChanges();
        page = fixture.nativeElement;
    };

    it('shows one row per bucket with a readable key, failure rate and p95 time', () => {
        render(buckets);
        const rows = page.querySelectorAll('tbody tr');

        expect(page.querySelector('h3')?.textContent).toBe('Prompts per domain');
        expect(page.querySelector('thead th')?.textContent).toBe('Domain');
        expect(rows[0].textContent).toContain('Foreign Exchange');
        expect(rows[0].textContent).toContain('25.0%');
        expect(rows[0].textContent).toContain('3.66 s');
        expect(rows[1].textContent).toContain('3');
        expect(rows[1].textContent).toContain('420 ms');
    });

    it('draws the volume of each bucket relative to the busiest one and marks failing buckets', () => {
        render(buckets);
        const bars = page.querySelectorAll<HTMLElement>('.bucket-table__bar');

        expect(bars[0].style.width).toBe('100%');
        expect(bars[1].style.width).toBe('25%');
        expect(page.querySelectorAll('.bucket-table__failing').length).toBe(1);
    });

    it('explains an empty period', () => {
        render([]);

        expect(page.querySelector('tbody')?.textContent).toContain('No prompts in the selected period.');
    });
});
