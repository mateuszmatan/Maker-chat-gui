import {Participant, StepStatus} from '../../model/admin-model';

export const STATUS_LABELS: Record<StepStatus, string> = {
    SUCCESS: 'Success',
    FAILED: 'Failed',
    REJECTED: 'Rejected',
    SKIPPED: 'Not reached',
    UNKNOWN: 'Not known',
};

export const participantName = (participant: Participant): string =>
    participant.role ? `${participant.name} ${participant.role}` : participant.name;
