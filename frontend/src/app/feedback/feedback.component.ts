import { Component, Input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import {FeedbackIssueReason, FeedbackService} from "../services/feedback.service";
import {NotificationService} from "../services/notification-service";

@Component({
    selector: 'app-feedback',
    standalone: true,
    imports: [CommonModule, FormsModule],
    templateUrl: './feedback.component.html',
    styleUrl: './feedback.component.css'
})
export class FeedbackComponent {
    @Input({ required: true }) eventId!: number;
    reasons: FeedbackIssueReason[] = [];
    showForm = false;
    selectedReasonId?: number;
    comment = '';
    submitted = false;
    alreadySubmitted = false;
    isSubmitting = false;
    constructor(
        private feedbackService: FeedbackService,
        private notificationService: NotificationService
    ) {}

    onThumbsUp(): void {
        if (this.submitted || this.isSubmitting) return;
        this.submit(true, undefined, undefined);
    }

    onThumbsDown(): void {
        if (this.submitted || this.isSubmitting) return;
        this.showForm = true;
        if (this.reasons.length === 0) {
            this.loadReasons();
        }
    }
    private loadReasons(): void {
        this.feedbackService.getReasons().subscribe({
            next: (reasons) => this.reasons = reasons,
            error: (err) => {
                console.error('Failed to load feedback reasons', err);
                this.notificationService.notifyError('Feedback', 'Could not load feedback options.');
            }
        });
    }

    onSubmitNegative(): void {
        if (this.selectedReasonId == null) return;  // guard — reason required
        this.submit(false, this.selectedReasonId, this.comment?.trim() || undefined);
    }
    cancel(): void {
        this.showForm = false;
        this.selectedReasonId = undefined;
        this.comment = '';
    }
    private submit(isPositive: boolean, issueReasonId?: number, comment?: string): void {
        this.isSubmitting = true;
        this.feedbackService.submitFeedback({
            eventId: this.eventId,
            isPositive,
            issueReasonId,
            comment
        }).subscribe({
            next: () => {
                this.submitted = true;
                this.showForm = false;
                this.isSubmitting = false;
            },
            error: (err) => {
                this.isSubmitting = false;
                if (err.status === 409) {
                    // already submitted for this answer (AC #8)
                    this.alreadySubmitted = true;
                    this.submitted = true;
                    this.showForm = false;
                } else {
                    console.error('Feedback submission failed', err);
                    this.notificationService.notifyError('Feedback', 'Could not submit feedback.');
                }
            }
        });
    }
}