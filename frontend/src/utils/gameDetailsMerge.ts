/** Backend often sends `image: ""` when box art is missing; we must not overwrite a good library cover. */
export const GAME_COVER_PLACEHOLDER =
    'https://placehold.co/300x400/000000/00ff00?text=No+Image';

function isNonEmptyString(v: unknown): v is string {
    return typeof v === 'string' && v.trim() !== '';
}

/**
 * Prefer the new detail response when it includes a real URL; otherwise keep the previous image.
 */
export function mergeDetailImage(
    parsed: { image?: unknown; boxArtUrl?: unknown; imageUrl?: unknown },
    previous: unknown
): string {
    for (const v of [parsed.image, parsed.boxArtUrl, parsed.imageUrl, previous]) {
        if (isNonEmptyString(v)) return v.trim();
    }
    return GAME_COVER_PLACEHOLDER;
}

export function mergeDetailTitle(parsed: { title?: unknown; name?: unknown }, previous: unknown): string {
    for (const v of [parsed.title, parsed.name, previous]) {
        if (isNonEmptyString(v)) return v.trim();
    }
    return 'Unknown';
}

/**
 * Unified `/api/games/{id}/achievements` often returns `[]` when the game row is missing in DB
 * or no providers are linked — do not clobber achievements already returned from `callGameDetails`.
 */
export function mergeAchievementLists(
    fromUnified: unknown,
    fromDetails: unknown
): unknown {
    const u = Array.isArray(fromUnified) ? fromUnified : [];
    const p = Array.isArray(fromDetails) ? fromDetails : [];
    if (u.length > 0) return u;
    if (p.length > 0) return p;
    return u;
}
