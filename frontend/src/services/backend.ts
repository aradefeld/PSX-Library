export const callBackend = async (xstsToken: string, xuid: string, uhs: string) => {
  try {
    const response = await fetch('/api/xbox/library', {
      method: 'GET',
      headers: {
        'Content-Type': 'application/json',
        'X-XSTS-Token': xstsToken,
        'X-XUID': xuid,
        'X-UHS': uhs,
      },
    });

    if (!response.ok) {
      throw new Error(`Backend call failed: ${response.statusText}`);
    }

    const data = await response.json();
    return data;
  } catch (error) {
    console.error("Error calling backend:", error);
    throw error;
  }
};

export const callProfile = async (xstsToken: string, xuid: string, uhs: string) => {
  try {
    const response = await fetch('/api/xbox/profile', {
      method: 'GET',
      headers: {
        'Content-Type': 'application/json',
        'X-XSTS-Token': xstsToken,
        'X-XUID': xuid,
        'X-UHS': uhs,
      },
    });

    if (!response.ok) {
      throw new Error(`Profile call failed: ${response.statusText}`);
    }

    return await response.json();
  } catch (error) {
    console.error("Error calling backend profile:", error);
    throw error;
  }
};

export const callFriends = async (xstsToken: string, xuid: string, uhs: string) => {
  try {
    const response = await fetch('/api/xbox/friends', {
      method: 'GET',
      headers: {
        'Content-Type': 'application/json',
        'X-XSTS-Token': xstsToken,
        'X-XUID': xuid,
        'X-UHS': uhs,
      },
    });

    if (!response.ok) {
      throw new Error(`Friends call failed: ${response.statusText}`);
    }

    return await response.json();
  } catch (error) {
    console.error("Error calling backend friends:", error);
    throw error;
  }
};

export const callGameDetails = async (
  xstsToken: string,
  xuid: string,
  uhs: string,
  scid: string,
  steamAppId?: string,
  xboxId?: string
) => {
  let url = `/api/xbox/game/${encodeURIComponent(scid)}`;
  const params = new URLSearchParams();
  if (steamAppId) params.append('steamAppId', steamAppId);
  if (xboxId) params.append('xboxId', xboxId);
  
  const queryString = params.toString();
  if (queryString) url += `?${queryString}`;

  const response = await fetch(url, {
    method: 'GET',
    headers: {
      'Content-Type': 'application/json',
      'X-XSTS-Token': xstsToken,
      'X-XUID': xuid,
      'X-UHS': uhs,
    },
  });
  if (!response.ok) {
    throw new Error(`Game details failed: ${response.statusText}`);
  }
  return response.json();
};

export const callUnifiedAchievements = async (
  gameId: string,
  xstsToken: string,
  xuid: string,
  uhs: string
) => {
  const response = await fetch(`/api/games/${gameId}/achievements`, {
    method: 'GET',
    headers: {
      'Content-Type': 'application/json',
      'X-XSTS-Token': xstsToken,
      'X-XUID': xuid,
      'X-UHS': uhs,
    },
  });
  if (!response.ok) {
    throw new Error(`Unified achievements failed: ${response.statusText}`);
  }
  return response.json();
};

export const callGameClips = async (xstsToken: string, xuid: string, uhs: string) => {
  const response = await fetch('/api/xbox/clips', {
    method: 'GET',
    headers: {
      'Content-Type': 'application/json',
      'X-XSTS-Token': xstsToken,
      'X-XUID': xuid,
      'X-UHS': uhs,
    },
  });
  if (!response.ok) throw new Error(`Clips call failed: ${response.statusText}`);
  return response.json();
};

export const callFriendClips = async (targetXuid: string) => {
  const response = await fetch(`/api/xbox/clips/${targetXuid}`, {
    method: 'GET',
    headers: {
      'Content-Type': 'application/json',
    },
  });
  if (!response.ok) throw new Error(`Friend clips call failed: ${response.statusText}`);
  return response.json();
};

export const callFriendLibrary = async (
  xstsToken: string,
  xuid: string,
  uhs: string,
  friendXuid: string
) => {
  const response = await fetch(`/api/xbox/library/${friendXuid}`, {
    method: 'GET',
    headers: {
      'Content-Type': 'application/json',
      'X-XSTS-Token': xstsToken,
      'X-XUID': xuid,
      'X-UHS': uhs,
    },
  });
  if (!response.ok) throw new Error(`Friend library failed: ${response.statusText}`);
  return response.json();
};

/** Redirects the browser to the backend Steam OpenID login endpoint. */
export const callSteamLogin = () => {
  window.location.href = '/api/steam/login';
};

/** Sends the Steam OpenID callback params to the backend for verification. */
export const callSteamCallback = async (params: string) => {
  const response = await fetch(`/api/steam/callback${params}`, {
    method: 'GET',
    headers: { 'Content-Type': 'application/json' },
  });
  if (!response.ok) throw new Error(`Steam callback failed: ${response.statusText}`);
  return response.json();
};

/** Resolves a Steam vanity URL (username) to a 64-bit Steam ID. */
export const fetchSteamIdFromVanity = async (vanityUrl: string): Promise<string | null> => {
  const response = await fetch(`/api/steam/resolve/${vanityUrl}`, {
    method: 'GET',
    headers: { 'Content-Type': 'application/json' },
  });
  if (!response.ok) throw new Error(`Steam resolve failed: ${response.statusText}`);
  const data = await response.json();
  return data.response?.steamid || null;
};

/** Links a Steam ID to the user's XUID account in the database. */
export const linkSteamToAccount = async (xuid: string, steamId: string) => {
  const response = await fetch('/api/steam/link', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ xuid, steamId }),
  });
  if (!response.ok) throw new Error(`Link Steam failed: ${response.statusText}`);
  return response.json();
};

/** Fetches genres for a game title from the RAWG API proxy. */
export const fetchGameGenres = async (gameName: string): Promise<string[]> => {
  const response = await fetch(`/api/rawg/genres?name=${encodeURIComponent(gameName)}`, {
    method: 'GET',
    headers: { 'Content-Type': 'application/json' },
  });
  if (!response.ok) throw new Error(`Fetch genres failed: ${response.statusText}`);
  return response.json();
};

/** Fetches the Steam persona name for a given Steam ID. */
export const fetchSteamPersonaName = async (steamId: string): Promise<string | null> => {
  const response = await fetch(`/api/steam/profile/${steamId}`, {
      method: 'GET',
      headers: { 'Content-Type': 'application/json' },
  });
  if (!response.ok) return null;
  const data = await response.json();
  return data.response?.players?.[0]?.personaname || null;
};

/** Returns the Steam ID linked to the user's account in the database, if any. */
export const fetchLinkedSteamId = async (xuid: string): Promise<string | null> => {
  const response = await fetch('/api/user/steam-id', {
    method: 'GET',
    headers: { 'X-XUID': xuid },
  });
  if (!response.ok) return null;
  const data = await response.json();
  return data.steamId || null;
};

/** Fetches recommended games based on global community playtime. */
export const callRecommendations = async (xstsToken: string, xuid: string, uhs: string, genre: string = "", sortBy: string = "default") => {
  const params = new URLSearchParams();
  if (genre) params.append('genre', genre);
  if (sortBy) params.append('sortBy', sortBy);

  const queryString = params.toString();
  const url = `/api/xbox/recommendations${queryString ? `?${queryString}` : ''}`;

  const response = await fetch(url, {
    method: 'GET',
    headers: {
      'Content-Type': 'application/json',
      'X-XSTS-Token': xstsToken,
      'X-XUID': xuid,
      'X-UHS': uhs,
    },
  });
  if (!response.ok) throw new Error(`Recommendations call failed: ${response.statusText}`);
  return response.json();
};

/** Links a PSN account using an auth code or npsso. */
export const linkPsnAccount = async (xuid: string, accessCode?: string, npsso?: string) => {
  const response = await fetch('/api/psn/link', {
    method: 'POST',
    headers: { 
      'Content-Type': 'application/json',
      'X-XUID': xuid
    },
    body: JSON.stringify({ accessCode, npsso }),
  });
  if (!response.ok) throw new Error(`Link PSN failed: ${response.statusText}`);
  return response.json();
};

/** Unlinks a PSN account from the user profile. */
export const unlinkPsnAccount = async (xuid: string) => {
  const response = await fetch('/api/psn/unlink', {
    method: 'POST',
    headers: { 'X-XUID': xuid }
  });
  if (!response.ok) throw new Error(`Unlink PSN failed: ${response.statusText}`);
  return response.json();
};

/** Returns the PSN status linked to the user's account. */
export const fetchPsnStatus = async (xuid: string): Promise<{ linked: boolean, onlineId: string }> => {
  const response = await fetch('/api/psn/status', {
    method: 'GET',
    headers: { 'X-XUID': xuid },
  });
  if (!response.ok) return { linked: false, onlineId: "" };
  return response.json();
};