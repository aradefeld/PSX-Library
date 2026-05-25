import { describe, expect, it } from 'vitest';
import { mergeAchievementLists, mergeDetailImage } from './gameDetailsMerge';

describe('mergeDetailImage', () => {
    it('keeps a previous cover when the API sends an empty string', () => {
        expect(mergeDetailImage({ image: '' }, 'https://example.com/cover.png')).toBe('https://example.com/cover.png');
    });

    it('uses a new non-empty image from the response', () => {
        expect(mergeDetailImage({ image: 'https://xbox.com/boxart.png' }, 'https://old.com/a.png')).toBe('https://xbox.com/boxart.png');
    });
});

describe('mergeAchievementLists', () => {
    it('keeps details achievements when unified returns an empty list', () => {
        const fromDetails = [{ id: '1', name: 'A' }];
        const merged = mergeAchievementLists([], fromDetails) as unknown[];
        expect(merged).toEqual(fromDetails);
    });

    it('uses unified when it has items', () => {
        const fromUnified = [{ id: '2', name: 'B' }];
        const merged = mergeAchievementLists(fromUnified, [{ id: '1' }]) as unknown[];
        expect(merged).toEqual(fromUnified);
    });
});
