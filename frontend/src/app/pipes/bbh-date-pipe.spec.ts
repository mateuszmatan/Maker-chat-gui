import { BbhDatePipe } from './bbh-date-pipe';

describe('BbhDatePipe', () => {
  const pipe = new BbhDatePipe();

  it('formats a date as month, day, year and time', () => {
    expect(pipe.transform(new Date(2026, 11, 5, 9, 7, 3))).toBe('12/05/2026 09:07');
  });

  it('adds seconds on request', () => {
    expect(pipe.transform(new Date(2026, 11, 5, 9, 7, 3), true)).toBe('12/05/2026 09:07:03');
  });

  it('accepts the timestamp text sent by the backend', () => {
    expect(pipe.transform('2026-12-11T14:49:51.262087', true)).toBe('12/11/2026 14:49:51');
  });

  it('shows nothing for a missing date and a marker for an invalid one', () => {
    expect(pipe.transform(null)).toBe('');
    expect(pipe.transform(undefined)).toBe('');
    expect(pipe.transform('not a date')).toBe('Invalid Date');
  });
});
