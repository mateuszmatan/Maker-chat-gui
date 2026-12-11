import {DurationPipe} from './duration-pipe';

describe('DurationPipe', () => {
    const pipe = new DurationPipe();

    it('shows milliseconds, seconds and a dash for an unknown duration', () => {
        expect(pipe.transform(45)).toBe('45 ms');
        expect(pipe.transform(2500)).toBe('2.50 s');
        expect(pipe.transform(null)).toBe('–');
    });
});
