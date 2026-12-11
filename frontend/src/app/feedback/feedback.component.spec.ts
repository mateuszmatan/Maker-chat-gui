import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { HttpResponse } from '@angular/common/http';
import { FeedbackComponent } from './feedback.component';
import {FeedbackService} from "../services/feedback.service";
import {NotificationService} from "../services/notification-service";


describe('FeedbackComponent', () => {
    let fixture: ComponentFixture<FeedbackComponent>;
    let component: FeedbackComponent;
    let feedbackServiceMock: jasmine.SpyObj<FeedbackService>;
    let notificationServiceMock: jasmine.SpyObj<NotificationService>;
    beforeEach(async () => {
        feedbackServiceMock = jasmine.createSpyObj('FeedbackService', ['getReasons', 'submitFeedback']);
        notificationServiceMock = jasmine.createSpyObj('NotificationService', ['notifyError']);
        await TestBed.configureTestingModule({
            imports: [FeedbackComponent],
            providers: [
                { provide: FeedbackService, useValue: feedbackServiceMock },
                { provide: NotificationService, useValue: notificationServiceMock }
            ]
        }).compileComponents();
        fixture = TestBed.createComponent(FeedbackComponent);
        component = fixture.componentInstance;
        component.eventId = 4581;
        fixture.detectChanges();
    });
    it('should create', () => {
        expect(component).toBeTruthy();
    });
    // --- Thumbs up ---
    it('should submit positive feedback immediately on thumbs up', () => {
        feedbackServiceMock.submitFeedback.and.returnValue(of(new HttpResponse<string>({ status: 200, body: 'Thanks for your feedback' })));
        component.onThumbsUp();
        expect(feedbackServiceMock.submitFeedback).toHaveBeenCalledWith({
            eventId: 4581,
            isPositive: true,
            issueReasonId: undefined,
            comment: undefined
        });
        expect(component.submitted).toBeTrue();
    });
    // --- Thumbs down opens form and loads reasons ---
    it('should open the form and load reasons on thumbs down', () => {
        feedbackServiceMock.getReasons.and.returnValue(of([
            { reasonId: 1, reasonName: 'Wrong result' },
            { reasonId: 2, reasonName: 'Missing information' }
        ]));
        component.onThumbsDown();
        expect(component.showForm).toBeTrue();
        expect(feedbackServiceMock.getReasons).toHaveBeenCalled();
        expect(component.reasons.length).toBe(2);
    });
    // --- Submit blocked without a reason ---
    it('should not submit negative feedback when no reason is selected', () => {
        component.selectedReasonId = undefined;
        component.onSubmitNegative();
        expect(feedbackServiceMock.submitFeedback).not.toHaveBeenCalled();
    });
    // --- Successful negative submit ---
    it('should submit negative feedback with a reason and show confirmation', () => {
        feedbackServiceMock.submitFeedback.and.returnValue(of(new HttpResponse<string>({ status: 200, body: 'Thanks for your feedback' })));
        component.selectedReasonId = 1;
        component.comment = 'The numbers were off';
        component.onSubmitNegative();
        expect(feedbackServiceMock.submitFeedback).toHaveBeenCalledWith({
            eventId: 4581,
            isPositive: false,
            issueReasonId: 1,
            comment: 'The numbers were off'
        });
        expect(component.submitted).toBeTrue();
        expect(component.showForm).toBeFalse();
    });
    // --- 409 already submitted ---
    it('should show already-submitted message when backend returns 409', () => {
        feedbackServiceMock.submitFeedback.and.returnValue(
            throwError(() => ({ status: 409 }))
        );
        component.onThumbsUp();
        expect(component.alreadySubmitted).toBeTrue();
        expect(component.submitted).toBeTrue();
    });
    // --- Non-409 error ---
    it('should notify error on a non-409 failure', () => {
        feedbackServiceMock.submitFeedback.and.returnValue(
            throwError(() => ({ status: 500 }))
        );
        component.onThumbsUp();
        expect(notificationServiceMock.notifyError).toHaveBeenCalled();
        expect(component.submitted).toBeFalse();
    });

    // --- Cancel resets without submitting ---
    it('should reset the form on cancel without submitting', () => {
        component.showForm = true;
        component.selectedReasonId = 1;
        component.comment = 'some text';
        component.cancel();
        expect(component.showForm).toBeFalse();
        expect(component.selectedReasonId).toBeUndefined();
        expect(component.comment).toBe('');
        expect(feedbackServiceMock.submitFeedback).not.toHaveBeenCalled();
    });
});