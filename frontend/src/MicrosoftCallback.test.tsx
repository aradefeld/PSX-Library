import { render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import MicrosoftCallback from './MicrosoftCallback';

const navigateMock = vi.fn();

vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom');
  return {
    ...actual,
    useNavigate: () => navigateMock,
  };
});

describe('MicrosoftCallback', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    navigateMock.mockReset();
    window.history.replaceState({}, '', '/microsoft-callback?code=test-code');
  });

  it('shows loading message while processing', () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      json: async () => ({ message: 'ok' }),
      headers: {
        get: () => null,
      },
    } as unknown as Response);

    render(
      <MemoryRouter>
        <MicrosoftCallback />
      </MemoryRouter>,
    );

    expect(screen.getByText('Processing Microsoft authentication')).toBeInTheDocument();
  });

  it('navigates to dashboard success when callback returns 200 without redirect header', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      json: async () => ({ message: 'ok' }),
      headers: {
        get: () => null,
      },
    } as unknown as Response);

    render(
      <MemoryRouter>
        <MicrosoftCallback />
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(navigateMock).toHaveBeenCalledWith('/dashboard?status=xbox_auth_success');
    });
  });
});
