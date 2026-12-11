import { ComponentFixture, TestBed } from '@angular/core/testing';

import { ChatHistoryEvent } from './chat-history-event';

describe('ChatHistoryEvent', () => {
  let component: ChatHistoryEvent;
  let fixture: ComponentFixture<ChatHistoryEvent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ChatHistoryEvent]
    })
    .compileComponents();

    fixture = TestBed.createComponent(ChatHistoryEvent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
