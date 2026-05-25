import { beforeEach, describe, expect, it, vi } from 'vitest';
import { callBackend, callGameDetails } from './backend';

describe('backend service helpers', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('callBackend sends required auth headers', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      json: async () => ({ titles: [] }),
    } as Response);

    await callBackend('xsts-token', 'xuid-1', 'uhs-1');

    expect(fetchMock).toHaveBeenCalledWith(
      '/api/xbox/library',
      expect.objectContaining({
        method: 'GET',
        headers: expect.objectContaining({
          'Content-Type': 'application/json',
          'X-XSTS-Token': 'xsts-token',
          'X-XUID': 'xuid-1',
          'X-UHS': 'uhs-1',
        }),
      }),
    );
  });

  it('callBackend throws when backend responds non-200', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: false,
      statusText: 'Unauthorized',
    } as Response);

    await expect(callBackend('xsts-token', 'xuid-1', 'uhs-1')).rejects.toThrow(
      'Backend call failed: Unauthorized',
    );
  });

  it('callGameDetails appends query params for merged game requests', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      json: async () => ({ achievements: [] }),
    } as Response);

    await callGameDetails('xsts-token', 'xuid-1', 'uhs-1', '12345', '76561198000000000', 'xbox-scid');

    expect(fetchMock).toHaveBeenCalledWith(
      '/api/xbox/game/12345?steamAppId=76561198000000000&xboxId=xbox-scid',
      expect.any(Object),
    );
  });
});
