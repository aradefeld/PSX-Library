const express = require('express');
const cors = require('cors');
const { 
    exchangeCodeForAccessToken, 
    exchangeNpssoForCode,
    getUserTitles, 
    getBasicPresence, 
    exchangeRefreshTokenForAuthTokens,
    getTitleTrophies,
    getUserTrophiesForTitle,
    getUserTrophyTitles
} = require('psn-api');

const app = express();
const PORT = 8081;

app.use(cors());
app.use(express.json());

// Endpoint 1: Exchange Auth Code OR NPSSO for Access Token
app.post('/api/psn/auth', async (req, res) => {
    const { accessCode, npsso } = req.body;
    console.log(`Received auth request: ${npsso ? 'NPSSO' : 'AccessCode'}`);
    
    try {
        let authorization;
        if (npsso) {
            console.log('Exchanging NPSSO for code...');
            const code = await exchangeNpssoForCode(npsso);
            console.log('Exchanging code for tokens...');
            authorization = await exchangeCodeForAccessToken(code, {
                redirectUri: "com.scee.psxandroid.scecompcall://redirect"
            });
        } else if (accessCode) {
            authorization = await exchangeCodeForAccessToken(accessCode, {
                redirectUri: "com.scee.psxandroid.scecompcall://redirect"
            });
        } else {
            return res.status(400).json({ error: 'accessCode or npsso is required' });
        }
        console.log('Authentication successful');
        res.json({ authorization });
    } catch (error) {
        console.error('PSN Auth Error:', error.message || error);
        res.status(500).json({ 
            error: 'Failed to authenticate with PSN', 
            message: error.message,
            stack: error.stack
        });
    }
});

// Helper: Convert ISO-8601 duration (PT15H30M) to minutes
function parseIsoDuration(duration) {
    if (!duration) return 0;
    const matches = duration.match(/PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?/);
    if (!matches) return 0;
    const hours = parseInt(matches[1] || 0);
    const minutes = parseInt(matches[2] || 0);
    // We ignore seconds for minutes_played
    return (hours * 60) + minutes;
}

// Endpoint 2: Get Library and Profile
app.post('/api/psn/library', async (req, res) => {
    let { authorization } = req.body;
    if (!authorization || !authorization.accessToken) {
        return res.status(400).json({ error: 'Valid authorization object is required' });
    }

    let refreshedAuth = null;
    let authObj = authorization;

    const attemptFetch = async (currentAuth) => {
        // Fetch trophy titles (Game Library)
        const userTitlesResponse = await getUserTitles(
            { accessToken: currentAuth.accessToken },
            "me"
        );

        const games = (userTitlesResponse.trophyTitles || []).map(g => {
            return {
                npCommunicationId: g.npCommunicationId,
                trophyTitleName: g.trophyTitleName,
                trophyTitleIconUrl: g.trophyTitleIconUrl,
                playDurationMinutes: parseIsoDuration(g.playDuration),
                lastPlayedDateTime: g.lastPlayedDateTime,
                platform: g.trophyTitlePlatform || 'PS4' // Defaulting to PS4 if missing
            };
        });

        let profile = null;
        try {
            const presence = await getBasicPresence({ accessToken: currentAuth.accessToken }, "me");
            profile = {
                onlineId: presence.basicPresence?.onlineId || 'PlayStation Player',
                avatarUrl: presence.basicPresence?.avatarUrls?.[0]?.avatarUrl || null
            };
        } catch (e) {
            console.error('Failed to fetch profile', e.message);
        }
        return { profile, games };
    };

    try {
        try {
            const data = await attemptFetch(authObj);
            return res.json({ ...data, refreshedAuth: null });
        } catch (err) {
            if (authObj.refreshToken) {
                console.log('Token possibly expired, attempting refresh...');
                authObj = await exchangeRefreshTokenForAuthTokens(authObj.refreshToken);
                refreshedAuth = authObj;
                const data = await attemptFetch(authObj);
                return res.json({ ...data, refreshedAuth });
            } else {
                throw err;
            }
        }
    } catch (error) {
        console.error('PSN Library Fetch Error:', error.message || error);
        res.status(500).json({ error: 'Failed to fetch PSN library', message: error.message });
    }
});

// Endpoint 3: Get Trophies for a specific game
app.post('/api/psn/trophies', async (req, res) => {
    let { authorization, npCommunicationId, npServiceName } = req.body;
    if (!authorization || !authorization.accessToken || !npCommunicationId) {
        return res.status(400).json({ error: 'authorization and npCommunicationId are required' });
    }

    const serviceName = npServiceName || "trophy"; // Default to 'trophy'
    let authObj = authorization;

    const fetchTrophies = async (currentAuth) => {
        console.log(`Attempting to fetch trophies for ID: ${npCommunicationId}, Service: ${serviceName}`);
        
        // 1. Get metadata for all trophies in this game
        const metadata = await getTitleTrophies(
            { accessToken: currentAuth.accessToken },
            npCommunicationId,
            "all",
            { npServiceName: serviceName }
        );
        console.log(`Found ${metadata.trophies?.length || 0} trophies in metadata`);

        // 2. Get user's progress for these trophies
        const progress = await getUserTrophiesForTitle(
            { accessToken: currentAuth.accessToken },
            "me",
            npCommunicationId,
            { npServiceName: serviceName }
        );
        console.log(`Found ${progress.trophies?.length || 0} user progress entries`);

        // 3. Merge them
        const mergedTrophies = (metadata.trophies || []).map(t => {
            const userProg = progress.trophies.find(p => p.trophyId === t.trophyId);
            return {
                id: t.trophyId,
                name: t.trophyName,
                description: t.trophyDetail,
                iconUrl: t.trophyIconUrl,
                rarity: t.trophyType,
                unlocked: userProg ? userProg.earned : false,
                unlockedAt: userProg ? userProg.earnedDateTime : null,
                progress: userProg ? userProg.progress : null
            };
        });

        return { trophies: mergedTrophies };
    };

    try {
        try {
            const data = await fetchTrophies(authObj);
            return res.json(data);
        } catch (err) {
            if (authObj.refreshToken && (err.message?.includes('expired') || err.status === 401)) {
                console.log('Token expired during trophy fetch, refreshing...');
                authObj = await exchangeRefreshTokenForAuthTokens(authObj.refreshToken);
                const data = await fetchTrophies(authObj);
                return res.json({ ...data, refreshedAuth: authObj });
            }
            throw err;
        }
    } catch (error) {
        console.error('PSN Trophy Fetch Error:', error.message || error);
        res.status(500).json({ error: 'Failed to fetch PSN trophies', message: error.message });
    }
});

// Endpoint 4: Get Trophy Summary for all titles
app.post('/api/psn/trophies/summary', async (req, res) => {
    let { authorization } = req.body;
    if (!authorization || !authorization.accessToken) {
        return res.status(400).json({ error: 'Valid authorization object is required' });
    }

    let authObj = authorization;

    const fetchSummary = async (currentAuth) => {
        const response = await getUserTrophyTitles(
            { accessToken: currentAuth.accessToken },
            "me"
        );
        
        const summaries = (response.trophyTitles || []).map(t => {
            return {
                npCommunicationId: t.npCommunicationId,
                progress: t.progress,
                earnedTrophies: t.earnedTrophies,     // { bronze, silver, gold, platinum }
                definedTrophies: t.definedTrophies    // { bronze, silver, gold, platinum }
            };
        });

        return { summaries };
    };

    try {
        try {
            const data = await fetchSummary(authObj);
            return res.json(data);
        } catch (err) {
            if (authObj.refreshToken) {
                authObj = await exchangeRefreshTokenForAuthTokens(authObj.refreshToken);
                const data = await fetchSummary(authObj);
                return res.json({ ...data, refreshedAuth: authObj });
            }
            throw err;
        }
    } catch (error) {
        console.error('PSN Trophy Summary Error:', error.message || error);
        res.status(500).json({ error: 'Failed to fetch PSN trophy summary', message: error.message });
    }
});

app.listen(PORT, () => {
    console.log(`PSN Backend Microservice running on http://localhost:${PORT}`);
});
