import { ComponentFixture, TestBed } from '@angular/core/testing';

import { SqlBubble } from './sql-bubble';

describe('SqlBubble', () => {
  let component: SqlBubble;
  let fixture: ComponentFixture<SqlBubble>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [SqlBubble]
    })
    .compileComponents();

    fixture = TestBed.createComponent(SqlBubble);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
