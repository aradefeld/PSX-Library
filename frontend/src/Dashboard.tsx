import { useEffect, useState, useRef, useMemo } from 'react';
import { useNavigate, useLocation, Link } from 'react-router-dom';
import { ChevronDown } from 'lucide-react';
import { callBackend, callFriends, callProfile, callGameDetails, fetchSteamIdFromVanity, linkSteamToAccount, fetchSteamPersonaName, callRecommendations, fetchLinkedSteamId, fetchPsnStatus, linkPsnAccount, unlinkPsnAccount, callUnifiedAchievements } from './services/backend';
import Navbar from './components/layout/Navbar';
import Footer from './components/layout/Footer';
import LenisScroll from './components/layout/LenisScroll';
import GameCard from './components/layout/GameCard';
import GameDetails from './GameDetails';
import SteamLoginButton from './SteamLoginButton';
import { mergeAchievementLists, mergeDetailImage, mergeDetailTitle } from './utils/gameDetailsMerge';


interface Game {
    id: string; // Internal UUID
    scid: string;
    title: string;
    image: string;
    playTime: string;
    minutesPlayed?: number;
    lastPlayedAt?: string;
    platform?: 'Steam' | 'Xbox' | 'PSN' | 'Multi';
    isSteam?: boolean;
    isXbox?: boolean;
    isPsn?: boolean;
    steamAppId?: string;
    xboxScid?: string;
    genres?: string[];
    psnBronze?: number;
    psnSilver?: number;
    psnGold?: number;
    psnPlatinum?: number;
    psnProgress?: number;
    psnPlatform?: string;
    developers?: string[];
    publishers?: string[];
    released?: string;
    metacritic?: number;
}

const getAuthParams = () => {
    return {
        xuid: localStorage.getItem('xuid'),
        uhs: localStorage.getItem('uhs'),
        xstsToken: localStorage.getItem('xsts_token')
    };
};

interface Friend {
    xuid: string;
    gamertag: string;
    gamerpic: string;
    presenceState: string;
    presenceText: string;
}

const SKELETON_COUNT = 10;
const SkeletonCard = () => (
    <div className="animate-pulse bg-black/30 border border-green-500/20 rounded-lg overflow-hidden">
        <div className="w-full aspect-[3/4] bg-slate-600/50" />
        <div className="p-2 space-y-2">
            <div className="h-4 bg-slate-600/50 rounded w-3/4" />
            <div className="h-3 bg-slate-600/50 rounded w-1/2" />
        </div>
    </div>
);

const Dashboard = () => {
    const navigate = useNavigate();
    const location = useLocation();
    const [games, setGames] = useState<Game[]>([]);
    const [visibleCount, setVisibleCount] = useState(0);
    const [friends, setFriends] = useState<Friend[]>([]);
    const [isLoading, setIsLoading] = useState(true);
    const [friendsLoading, setFriendsLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);
    const [friendsError, setFriendsError] = useState<string | null>(null);
    const [failedFriendAvatars, setFailedFriendAvatars] = useState<Set<string>>(new Set());
    const [friendsCollapsed, setFriendsCollapsed] = useState(false);
    const [gamertag, setGamertag] = useState<string | null>(null);
    const friendsListRef = useRef<HTMLDivElement>(null);

    const [recommendedGames, setRecommendedGames] = useState<any[]>([]);
    const [selectedGenre, setSelectedGenre] = useState<string>(() => 
        localStorage.getItem('selected_genre') || ''
    );
    const [searchQuery, setSearchQuery] = useState<string>(() =>
        localStorage.getItem('search_query') || ''
    );
    const [sortBy, setSortBy] = useState<string>(() => 
        localStorage.getItem('sort_by') || 'default'
    );
    const filteredAndSortedGames = useMemo(() => {
        let result = [...games];
        if (searchQuery.trim()) {
            const q = searchQuery.trim().toLowerCase();
            result = result.filter(g => g.title.toLowerCase().includes(q));
        }
        if (selectedGenre) {
            result = result.filter(g => g.genres?.includes(selectedGenre));
        }
        if (sortBy === 'alphabetical') {
            result.sort((a, b) => a.title.localeCompare(b.title));
        } else if (sortBy === 'timePlayed') {
            result.sort((a, b) => (b.minutesPlayed || 0) - (a.minutesPlayed || 0));
        } else {
            // default
            result.sort((a, b) => (b.minutesPlayed || 0) - (a.minutesPlayed || 0));
        }
        return result;
    }, [games, searchQuery, selectedGenre, sortBy]);

    const visibleGames = filteredAndSortedGames.slice(0, visibleCount);
    
    const [availableGenres, setAvailableGenres] = useState<string[]>([]);
    const [gameDetails, setGameDetails] = useState<any | null>(null);
    const [loadingDetails, setLoadingDetails] = useState(false);
    const [steamId, setSteamId] = useState<string | null>(localStorage.getItem('steam_id'));
    const [vanityUrl, setVanityUrl] = useState('');
    const [resolvingSteam, setResolvingSteam] = useState(false);
    const [steamPersona, setSteamPersona] = useState<string | null>(null);
    const [psnOnlineId, setPsnOnlineId] = useState<string | null>(null);
    const [isPsnLinked, setIsPsnLinked] = useState(false);
    const [psnUrl, setPsnUrl] = useState('');
    const [linkingPsn, setLinkingPsn] = useState(false);

    // On mount, hydrate steamId and PSN status from the database
    useEffect(() => {
        const { xuid } = getAuthParams();
        if (!xuid) return;

        if (!steamId) {
            fetchLinkedSteamId(xuid).then(id => {
                if (id) {
                    setSteamId(id);
                    localStorage.setItem('steam_id', id);
                }
            });
        }

        fetchPsnStatus(xuid).then(status => {
            setIsPsnLinked(status.linked);
            setPsnOnlineId(status.onlineId);
        });
    // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    // Link Steam ID to the user record in the backend when both are available
    useEffect(() => {
        const linkSteam = async () => {
            const { xuid, xstsToken, uhs } = getAuthParams();
            if (xuid && steamId) {
                try {
                    console.log('Linking Steam ID to account...', { xuid, steamId });
                    await linkSteamToAccount(xuid, steamId);
                    
                    // After linking, refresh the games list to pull in Steam games
                    if (xstsToken && uhs) {
                        const libraryData = await callBackend(xstsToken, xuid, uhs);
                        const parsedData = typeof libraryData === 'string' ? JSON.parse(libraryData) : libraryData;
                        
                        const transformedGames: Game[] = (parsedData.titles || [])
                            .map((title: any) => {
                                const minutesPlayed = parseInt(title.titleHistory?.minutesPlayed || "0", 10);
                                const hours = Math.floor(minutesPlayed / 60);
                                const minutes = minutesPlayed % 60;
                                const playTimeStr = hours > 0 ? `${hours}h ${minutes}m` : `${minutes}m`;
                        
                                const imageUrl = title.images?.find((img: any) => 
                                    img.type === "BoxArt" || img.type === "Poster"
                                )?.url || title.displayInfo?.imageIcon || 'https://placehold.co/300x400/000000/00ff00?text=No+Image';
                        
                                const plat = title.platform || 'Xbox';
                                const tid = title.titleId != null ? String(title.titleId) : '';
                                const steamId =
                                    title.steamAppId
                                    || (plat === 'Steam' && /^\d+$/.test(tid) ? tid : undefined);
                                return {
                                    id: title.id,
                                    scid: title.titleId || '',
                                    title: title.name || 'Unknown Game',
                                    image: imageUrl,
                                    playTime: playTimeStr,
                                    minutesPlayed: minutesPlayed,
                                    lastPlayedAt: title.titleHistory?.lastTimePlayed || '',
                                    platform: title.platform,
                                    isSteam: title.isSteam ?? plat === 'Steam',
                                    isXbox: title.isXbox,
                                    isPsn: title.isPsn,
                                    steamAppId: steamId,
                                    xboxScid: title.xboxScid,
                                    genres: title.genres || [],
                                    psnBronze: title.psnBronze,
                                    psnSilver: title.psnSilver,
                                    psnGold: title.psnGold,
                                    psnPlatinum: title.psnPlatinum,
                                    psnProgress: title.psnProgress,
                                    psnPlatform: title.psnPlatform,
                                    developers: title.developers || [],
                                    publishers: title.publishers || [],
                                    released: title.released || '',
                                    metacritic: title.metacritic
                                };  
                            })
                            .sort((a: Game, b: Game) => (b.minutesPlayed || 0) - (a.minutesPlayed || 0));
                        
                        setGames(transformedGames);
                    }
                } catch (err) {
                    console.error('Error linking Steam ID:', err);
                }
            }
        };
        linkSteam();
    }, [steamId, location.search]);
    
    useEffect(() => {
        const fetchGames = async () => {
            const params = new URLSearchParams(location.search);
            let xstsToken = params.get('xsts_token');
            let xuid = params.get('xuid');
            let uhs = params.get('uhs');

            if (xstsToken && xuid && uhs) {
                localStorage.setItem('xsts_token', xstsToken);
                localStorage.setItem('xuid', xuid);
                localStorage.setItem('uhs', uhs);
            } else {
                xstsToken = localStorage.getItem('xsts_token');
                xuid = localStorage.getItem('xuid');
                uhs = localStorage.getItem('uhs');
            }

            if (!xstsToken || !xuid || !uhs) {
                navigate('/');
                return;
            }

            try {
                setIsLoading(true);
                setError(null);
                setVisibleCount(0);
            
                const libraryData = await callBackend(xstsToken, xuid, uhs);
                
                const parsedData = typeof libraryData === 'string' 
                    ? JSON.parse(libraryData) 
                    : libraryData;
                        const transformedGames: Game[] = (parsedData.titles || [])
                            .map((title: any) => {
                                const minutesPlayed = parseInt(title.titleHistory?.minutesPlayed || "0", 10);
                                const hours = Math.floor(minutesPlayed / 60);
                                const minutes = minutesPlayed % 60;
                                const playTime = hours > 0 ? `${hours}h ${minutes}m` : `${minutes}m`;
                        
                                const image = title.images?.find((img: any) => 
                                    img.type === "BoxArt" || img.type === "Poster"
                                )?.url || title.displayInfo?.imageIcon || 'https://placehold.co/300x400/000000/00ff00?text=No+Image';
                        
                                const plat = title.platform || 'Xbox';
                                const tid = title.titleId != null ? String(title.titleId) : '';
                                const steamId =
                                    title.steamAppId
                                    || (plat === 'Steam' && /^\d+$/.test(tid) ? tid : undefined);
                                return {
                                    id: title.id,
                                    scid: title.titleId || '',
                                    title: title.name || 'Unknown Game',
                                    image: image,
                                    playTime: playTime,
                                    minutesPlayed: minutesPlayed,
                                    platform: title.platform,
                                    isSteam: title.isSteam ?? plat === 'Steam',
                                    isXbox: title.isXbox,
                                    isPsn: title.isPsn,
                                    steamAppId: steamId,
                                    xboxScid: title.xboxScid,
                                    lastPlayedAt: title.titleHistory?.lastTimePlayed || 'Unknown',
                                    genres: title.genres || [],
                                    psnBronze: title.psnBronze,
                                    psnSilver: title.psnSilver,
                                    psnGold: title.psnGold,
                                    psnPlatinum: title.psnPlatinum,
                                    psnProgress: title.psnProgress,
                                    psnPlatform: title.psnPlatform,
                                    developers: title.developers || [],
                                    publishers: title.publishers || [],
                                    released: title.released || '',
                                    metacritic: title.metacritic
                                };
                            })
                            .sort((a: Game, b: Game) => (b.minutesPlayed || 0) - (a.minutesPlayed || 0));
                        
                        setGames(transformedGames);
            } catch (err: any) {
                console.error('Error fetching games:', err);
                setError(err.message || 'Failed to load games');
            } finally {
                setIsLoading(false);
            }
        };

        fetchGames();
    }, [location.search, navigate]);

    // Save filter preferences to localStorage
    useEffect(() => {
        localStorage.setItem('selected_genre', selectedGenre);
    }, [selectedGenre]);

    useEffect(() => {
        localStorage.setItem('search_query', searchQuery);
    }, [searchQuery]);

    useEffect(() => {
        localStorage.setItem('sort_by', sortBy);
    }, [sortBy]);

    useEffect(() => {
        const fetchRecommendations = async () => {
            const { xstsToken, xuid, uhs } = getAuthParams();
            if (!xstsToken || !xuid || !uhs) return;
            try {
                const data = await callRecommendations(xstsToken, xuid, uhs, selectedGenre, sortBy);
                const parsed = typeof data === 'string' ? JSON.parse(data) : data;
                const titles = parsed.titles || [];
                setRecommendedGames(titles);
            } catch (err) {
                console.error('Error fetching recommendations:', err);
            }
        };
        fetchRecommendations();
    }, [location.search, selectedGenre, sortBy]);

    useEffect(() => {
        const genresSet = new Set<string>();
        
        recommendedGames.forEach((game: any) => {
            if (game.genres) {
                const gameGenres = Array.isArray(game.genres) 
                    ? game.genres 
                    : typeof game.genres === 'string' 
                        ? game.genres.split(',').map((g: string) => g.trim())
                        : [];
                gameGenres.forEach((g: string) => {
                    if (g) genresSet.add(g);
                });
            }
        });

        games.forEach((game: Game) => {
            if (game.genres && Array.isArray(game.genres)) {
                game.genres.forEach((g: string) => {
                    if (g) genresSet.add(g);
                });
            }
        });

        setAvailableGenres(Array.from(genresSet).sort());
    }, [recommendedGames, games]);

    const getAuthParams = () => {
        const params = new URLSearchParams(location.search);
        let xstsToken = params.get('xsts_token') || localStorage.getItem('xsts_token');
        let xuid = params.get('xuid') || localStorage.getItem('xuid');
        let uhs = params.get('uhs') || localStorage.getItem('uhs');
        return { xstsToken, xuid, uhs };
    };
    
    const handleGameClick = async (game: Game) => {
        const { xstsToken, xuid, uhs } = getAuthParams();
        if (!xstsToken || !xuid || !uhs) return;
        
        setGameDetails({
            title: game.title,
            image: game.image,
            stats: {
                playTimeFormatted: game.playTime,
                lastPlayedAt: game.lastPlayedAt || 'Unknown',
            },
            achievements: null,
            platform: game.platform,
            steamAppId: game.steamAppId,
            xboxScid: game.xboxScid,
            isXbox: game.isXbox,
            isSteam: game.isSteam,
            isPsn: game.isPsn,
            psnBronze: game.psnBronze,
            psnSilver: game.psnSilver,
            psnGold: game.psnGold,
            psnPlatinum: game.psnPlatinum,
            psnProgress: game.psnProgress,
            psnPlatform: game.psnPlatform,
            developers: game.developers || [],
            publishers: game.publishers || [],
            released: game.released || '',
            metacritic: game.metacritic
        });
        setLoadingDetails(true);
        try {
            // First fetch detailed metadata and Xbox-specific achievement info if available
            const data = await callGameDetails(xstsToken, xuid, uhs, game.scid, game.steamAppId, game.xboxScid);
            const parsed = typeof data === 'string' ? JSON.parse(data) : data;
            if (!parsed?.error) {
                setGameDetails((prev: any) => {
                    if (!prev) return prev;
                    const merged = { ...prev, ...parsed };
                    
                    // Preserve metadata if new response is empty or missing fields
                    if (!parsed.developers || (Array.isArray(parsed.developers) && parsed.developers.length === 0)) {
                        merged.developers = prev.developers;
                    }
                    if (!parsed.publishers || (Array.isArray(parsed.publishers) && parsed.publishers.length === 0)) {
                        merged.publishers = prev.publishers;
                    }
                    if (!parsed.released) {
                        merged.released = prev.released;
                    }
                    if (!parsed.metacritic) {
                        merged.metacritic = prev.metacritic;
                    }
                    if (!parsed.genres || (Array.isArray(parsed.genres) && parsed.genres.length === 0)) {
                        merged.genres = prev.genres;
                    }

                    merged.image = mergeDetailImage(parsed, prev.image);
                    return merged;
                });
            }

            if (game.id) {
                try {
                    const achData = await callUnifiedAchievements(game.id, xstsToken, xuid, uhs);
                    const achParsed = typeof achData === 'string' ? JSON.parse(achData) : achData;
                    if (achParsed) {
                        setGameDetails((prev: any) => {
                            if (!prev) return null;
                            const combined = mergeAchievementLists(achParsed.achievements, prev.achievements);
                            return { ...prev, achievements: combined };
                        });
                    }
                } catch (achErr) {
                    console.error('Error fetching unified achievements:', achErr);
                }
            }
        } catch (err) {
            console.error('Error fetching game details:', err);
        } finally {
            setLoadingDetails(false);
        }
    };

    const handleRecommendedGameClick = (game: any) => {
        const title = game.name || game.title || 'Unknown Game';
        const boxArt =
            game.images?.find((img: any) => img?.type === 'BoxArt' || img?.type === 'Poster')?.url
            || game.images?.[0]?.url
            || game.boxArtUrl
            || game.image
            || 'https://via.placeholder.com/300x400/000000/00ff00?text=No+Image';
        const genreList = typeof game.genres === 'string'
            ? game.genres.split(',').map((g: string) => g.trim()).filter(Boolean)
            : Array.isArray(game.genres) ? game.genres : [];
        const platform = game.platform || 'Unknown';
        const summary = `${title} is recommended based on your library trends.${genreList.length ? ` Genres: ${genreList.join(', ')}.` : ''} Platform: ${platform}.`;

        setGameDetails({
            title,
            image: boxArt,
            summary,
            stats: {
                playTimeFormatted: '—',
                lastPlayedAt: 'Unknown',
            },
            achievements: [],
            developers: game.developers || [],
            publishers: game.publishers || [],
            released: game.released || '',
            metacritic: game.metacritic,
            genres: genreList
        });
        setLoadingDetails(false);
    };
    
    const closeGameDetails = () => {
        setGameDetails(null);
    };

    const handleResolveSteam = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!vanityUrl.trim()) return;
        setResolvingSteam(true);
        try {
            const resolvedId = await fetchSteamIdFromVanity(vanityUrl.trim());
            if (resolvedId) {
                setSteamId(resolvedId);
                localStorage.setItem('steam_id', resolvedId);
                setVanityUrl('');
            } else {
                alert('Could not find a Steam account for that username.');
            }
        } catch (err: any) {
            console.error('Error resolving Steam ID:', err);
            alert('Failed to resolve Steam ID. Please try again.');
        } finally {
            setResolvingSteam(false);
        }
    };

    const handlePsnUrlSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        const { xuid } = getAuthParams();
        if (!xuid || !psnUrl.trim()) return;

        setLinkingPsn(true);
        try {
            let accessCode = null;
            let npsso = null;

            // Extract the code from the URL (look for ?code=... or &code=...)
            if (psnUrl.includes('code=')) {
                accessCode = psnUrl.split('code=')[1]?.split('&')[0];
            } else if (psnUrl.includes('://')) {
                const urlObj = new URL(psnUrl);
                accessCode = urlObj.searchParams.get('code');
            } else if (psnUrl.length > 50 && !psnUrl.includes(' ')) {
                // Heuristic: If it's a long string without spaces/URLs, it's likely an NPSSO
                npsso = psnUrl;
            }

            if (!accessCode && !npsso) {
                alert('Invalid URL or Token format. Please paste the entire Redirect URL OR your SSO Token (npsso).');
                return;
            }

            console.log('Linking PSN...', { hasCode: !!accessCode, hasNpsso: !!npsso });
            const result = await linkPsnAccount(xuid, accessCode || undefined, npsso || undefined);
            if (result.success) {
                setIsPsnLinked(true);
                setPsnOnlineId(result.onlineId);
                setPsnUrl('');
                alert('Successfully linked PlayStation Account!');
                window.location.reload(); 
            }
        } catch (err: any) {
            console.error('Error linking PSN:', err);
            alert(`Failed to link PSN: ${err.message || 'Unknown error'}`);
        } finally {
            setLinkingPsn(false);
        }
    };

    const handlePsnUnlink = async () => {
        if (!window.confirm('Are you sure you want to disconnect your PlayStation account? Your PlayStation library will be removed from this view.')) {
            return;
        }

        const { xuid } = getAuthParams();
        if (!xuid) return;

        try {
            const result = await unlinkPsnAccount(xuid);
            if (result.success) {
                setIsPsnLinked(false);
                setPsnOnlineId(null);
                alert('Successfully disconnected PlayStation Account.');
                window.location.reload(); 
            }
        } catch (err: any) {
            console.error('Error unlinking PSN:', err);
            alert(`Failed to disconnect PSN: ${err.message || 'Unknown error'}`);
        }
    };

    useEffect(() => {
        setVisibleCount(0);
        if (!isLoading && filteredAndSortedGames.length > 0) {
            const batchSize = 5;
            let current = 0;

            const reveal = () => {
                current += batchSize;
                setVisibleCount(Math.min(current, filteredAndSortedGames.length));
                if (current < filteredAndSortedGames.length) {
                    requestAnimationFrame(reveal);
                }
            };

            const id = requestAnimationFrame(reveal);
            return () => cancelAnimationFrame(id);
        } else if (!isLoading) {
            setVisibleCount(filteredAndSortedGames.length);
        }
    }, [isLoading, filteredAndSortedGames]);

    useEffect(() => {
        const fetchProfile = async () => {
            const params = new URLSearchParams(location.search);
            let xstsToken = params.get('xsts_token');
            let xuid = params.get('xuid');
            let uhs = params.get('uhs');
            if (xstsToken && xuid && uhs) {
                localStorage.setItem('xsts_token', xstsToken);
                localStorage.setItem('xuid', xuid);
                localStorage.setItem('uhs', uhs);
            } else {
                xstsToken = localStorage.getItem('xsts_token');
                xuid = localStorage.getItem('xuid');
                uhs = localStorage.getItem('uhs');
            }
            if (!xstsToken || !xuid || !uhs) return;
            try {
                const profileData = await callProfile(xstsToken, xuid, uhs);
                const settings = profileData?.profileUsers?.[0]?.settings;
                const gtag = settings?.find((s: { id: string }) => s.id === 'Gamertag')?.value;
                setGamertag(gtag || null);
            } catch (err) {
                console.error('Error fetching profile:', err);
                setGamertag(null);
            }
        };
        fetchProfile();
    }, [location.search]);

    useEffect(() => {
        if (!steamId) { setSteamPersona(null); return; }
        const cached = localStorage.getItem('steam_persona');
        if (cached) { setSteamPersona(cached); return; }
        fetchSteamPersonaName(steamId).then(name => {
            if (name) {
                setSteamPersona(name);
                localStorage.setItem('steam_persona', name);
            }
        });
    }, [steamId]);

    useEffect(() => {
        const fetchFriendsData = async () => {
            const params = new URLSearchParams(location.search);
            let xstsToken = params.get('xsts_token');
            let xuid = params.get('xuid');
            let uhs = params.get('uhs');

            if (xstsToken && xuid && uhs) {
                localStorage.setItem('xsts_token', xstsToken);
                localStorage.setItem('xuid', xuid);
                localStorage.setItem('uhs', uhs);
            } else {
                xstsToken = localStorage.getItem('xsts_token');
                xuid = localStorage.getItem('xuid');
                uhs = localStorage.getItem('uhs');
            }

            if (!xstsToken || !xuid || !uhs) {
                return;
            }

            try {
                setFriendsLoading(true);
                setFriendsError(null);

                const response = await callFriends(xstsToken, xuid, uhs);
                const data = typeof response === 'string' ? JSON.parse(response) : response;

                if (data && data.people) {
                    const mappedFriends: Friend[] = data.people.map((person: any) => {
                        let pic = person.displayPicRaw;
                        if (!pic) {
                            pic = 'https://placehold.co/150';
                        } else if (pic.startsWith('http://')) {
                            pic = pic.replace('http://', 'https://');
                        } else if (pic.startsWith('//')) {
                            pic = 'https:' + pic;
                        }

                        return {
                            xuid: person.xuid,
                            gamertag: person.gamertag,
                            gamerpic: pic,
                            presenceState: person.presenceState || 'Offline',
                            presenceText: person.presenceText || 'Offline',
                        };
                    });
                    setFriends(mappedFriends);
                    setFailedFriendAvatars(new Set());
                } else {
                    setFriends([]);
                    setFailedFriendAvatars(new Set());
                }
            } catch (err: any) {
                console.error('Error fetching friends:', err);
                setFriendsError(err.message || 'Failed to load friends');
            } finally {
                setFriendsLoading(false);
            }
        };

        fetchFriendsData();
    }, [location.search]);

    return (
        <>
           <Navbar />
            <LenisScroll />
            <div className="min-h-screen bg-black pt-20 green-hero-gradient">
            <div className="max-w-7xl mx-auto px-6 md:px-16 lg:px-24 xl:px-32 py-12 relative z-10">
                    <h1 className="text-4xl font-semibold mb-8 text-white text-center">
                    {gamertag && (
                            <span className="bg-gradient-to-r from-blue-400 to-green-500 bg-clip-text text-transparent">{gamertag}</span>
                        )}
                        {gamertag && steamPersona && (
                            <span className="text-slate-500 mx-3">|</span>
                        )}
                        {steamPersona && (
                            <span className="bg-gradient-to-r from-green-500 to-blue-400 bg-clip-text text-transparent">{steamPersona}</span>
                        )}
                        {psnOnlineId && (
                             <>
                                <span className="text-slate-500 mx-3">|</span>
                                <span className="bg-[#003087] bg-clip-text text-transparent">{psnOnlineId}</span>
                             </>
                        )}
                        {!gamertag && !steamPersona && !psnOnlineId && (
                            <span className="bg-gradient-to-r from-blue-400 to-green-500 bg-clip-text text-transparent">Dashboard</span>
                        )}
                    </h1>
                    <div className="flex flex-col lg:flex-row lg:items-start lg:gap-6 w-full">
                        <div className="w-full max-w-5xl mx-auto lg:mx-0 lg:flex-1 lg:min-w-0">
                            {/* Filter & Sort Bar */}
                            {!isLoading && games.length > 0 && (
                                <div className="mb-5 rounded-xl border border-green-500/20 bg-black/40 backdrop-blur-sm p-3 md:p-4 space-y-3">
                                    <div className="flex flex-col gap-3 md:flex-row md:items-center">
                                        <span className="text-xs text-slate-400 font-medium md:whitespace-nowrap">
                                            {filteredAndSortedGames.length === games.length
                                                ? `${games.length} games`
                                                : `${filteredAndSortedGames.length} of ${games.length} games`}
                                        </span>
                                        <div className="flex items-center gap-2 w-full md:ml-auto md:max-w-md">
                                            <svg className="w-4 h-4 text-green-500 shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                                                <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M21 21l-4.35-4.35m1.85-5.15a7 7 0 11-14 0 7 7 0 0114 0z" />
                                            </svg>
                                            <input
                                                type="text"
                                                value={searchQuery}
                                                onChange={(e) => setSearchQuery(e.target.value)}
                                                placeholder="Search games..."
                                                className="w-full bg-black/60 border border-white/10 hover:border-green-500/40 focus:border-green-500 rounded-lg px-3 py-2 text-sm text-white placeholder-slate-500 focus:outline-none transition-colors"
                                            />
                                        </div>
                                    </div>

                                    <div className="flex flex-col gap-2 sm:flex-row sm:flex-wrap sm:items-center">
                                        {availableGenres.length > 0 && (
                                            <div className="flex items-center gap-2 min-w-0">
                                                <svg className="w-4 h-4 text-green-500 shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                                                    <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M3 4a1 1 0 011-1h16a1 1 0 011 1v2.586a1 1 0 01-.293.707l-6.414 6.414a1 1 0 00-.293.707V17l-4 4v-6.586a1 1 0 00-.293-.707L3.293 7.293A1 1 0 013 6.586V4z" />
                                                </svg>
                                                <select
                                                    value={selectedGenre}
                                                    onChange={(e) => setSelectedGenre(e.target.value)}
                                                    className="w-full sm:w-auto bg-black/60 border border-white/10 hover:border-green-500/40 focus:border-green-500 rounded-lg px-3 py-2 text-sm text-white focus:outline-none transition-colors cursor-pointer"
                                                >
                                                    <option value="">All Genres</option>
                                                    {availableGenres.map((genre) => (
                                                        <option key={genre} value={genre}>{genre}</option>
                                                    ))}
                                                </select>
                                            </div>
                                        )}

                                        <div className="flex items-center gap-2 min-w-0">
                                            <svg className="w-4 h-4 text-green-500 shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                                                <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M3 6h18M7 12h10M11 18h2" />
                                            </svg>
                                            <select
                                                value={sortBy}
                                                onChange={(e) => setSortBy(e.target.value)}
                                                className="w-full sm:w-auto bg-black/60 border border-white/10 hover:border-green-500/40 focus:border-green-500 rounded-lg px-3 py-2 text-sm text-white focus:outline-none transition-colors cursor-pointer"
                                            >
                                                <option value="default">Most Played</option>
                                                <option value="alphabetical">A - Z</option>
                                            </select>
                                        </div>

                                        {(selectedGenre || searchQuery.trim()) && (
                                            <button
                                                onClick={() => {
                                                    setSelectedGenre('');
                                                    setSearchQuery('');
                                                }}
                                                className="sm:ml-auto flex items-center justify-center gap-1.5 px-3 py-2 bg-green-500/10 border border-green-500/30 rounded-lg text-xs text-green-400 hover:bg-green-500/20 transition-colors"
                                            >
                                                <span>Clear Filters</span>
                                                <span className="text-green-500 font-bold">×</span>
                                            </button>
                                        )}
                                    </div>
                                </div>
                            )}

                            <div className="bg-black/50 border border-green-500/20 rounded-xl p-8 backdrop-blur-sm">
                                <div className="mb-12">
                                {isLoading ? (
                                        <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 gap-3 mb-8">
                                            {Array.from({ length: SKELETON_COUNT }).map((_, i) => (
                                                <SkeletonCard key={i} />
                                            ))}
                                        </div>
                                    ) : error ? (
                                        <div className="flex items-center justify-center py-12">
                                            <div className="text-red-500 text-xl">Error: {error}</div>
                                        </div>
                                    ) : games.length === 0 ? (
                                        <div className="flex items-center justify-center py-12">
                                            <div className="text-slate-400 text-xl">No games found</div>
                                        </div>
                                    ) : (
                                        <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 gap-3 mb-8">
                                            {visibleGames.map((game, index) => (
                                                <div
                                                    key={game.id}
                                                    className="animate-fadeIn"
                                                    style={{ animationDelay: `${index * 30}ms` }}
                                                >
                                                    <GameCard
                                                        title={game.title}
                                                        image={game.image}
                                                        playTime={game.playTime}
                                                        platform={game.platform}
                                                        isSteam={game.isSteam}
                                                        isXbox={game.isXbox}
                                                        isPsn={game.isPsn}
                                                        appId={game.steamAppId}
                                                        metacritic={game.metacritic}
                                                        developers={game.developers}
                                                        publishers={game.publishers}
                                                        released={game.released}
                                                        onClick={() => handleGameClick(game)}
                                                    />
                                                </div>
                                            ))}
                                        </div>
                                    )}
                                </div>
                            </div>
                        </div>
                        <div className="w-full lg:w-80 shrink-0 self-start mt-6 lg:mt-0">
                        <div className="bg-black/50 border border-green-500/20 rounded-xl overflow-hidden backdrop-blur-sm flex flex-col max-h-[min(85vh,600px)]">
                                <button
                                    type="button"
                                    onClick={() => setFriendsCollapsed(!friendsCollapsed)}
                                    className="sticky top-0 z-10 shrink-0 w-full flex items-center justify-between p-4 text-left hover:bg-green-500/5 transition bg-black/50 backdrop-blur-sm"
                                >
                                    <h2 className="text-xl font-semibold text-white">Friends</h2>
                                    <ChevronDown className={`w-5 h-5 text-green-500 transition-transform shrink-0 ${friendsCollapsed ? '-rotate-90' : ''}`} />
                                </button>
                                {!friendsCollapsed && (
                                        <div className="flex-1 min-h-0 flex flex-col overflow-hidden px-4 pb-4">
                                        {friendsLoading ? (
                                            <div className="text-green-500 py-4">Loading friends...</div>
                                        ) : friendsError ? (
                                            <div className="text-red-500 py-4">{friendsError}</div>
                                        ) : friends.length === 0 ? (
                                            <div className="text-slate-400 py-4">No friends found.</div>
                                        ) : (
                                            <div
                                            ref={friendsListRef}
                                            data-lenis-prevent
                                            className="friends-scroll flex-1 min-h-0 overflow-y-auto space-y-4 pr-1"
                                        >
                                                                                              {friends.map((friend) => (
                                                    <Link
                                                        key={friend.xuid}
                                                        to={`/library/${friend.xuid}?gamertag=${encodeURIComponent(friend.gamertag)}`}
                                                        className="block"
                                                    >
                                                        <div className="p-3 border border-green-500/20 rounded-lg bg-black/30 flex items-center gap-3 shrink-0 hover:border-green-500/40 transition cursor-pointer">
                                                            <div className="w-10 h-10 rounded-full overflow-hidden bg-green-500/20 flex items-center justify-center shrink-0">
                                                                <img
                                                                    src={failedFriendAvatars.has(friend.xuid)
                                                                        ? '/faviconx.png'
                                                                        : friend.gamerpic}
                                                                    alt={friend.gamertag}
                                                                    className="w-full h-full object-cover"
                                                                    onError={() =>
                                                                        setFailedFriendAvatars((prev) => {
                                                                            if (prev.has(friend.xuid)) return prev;
                                                                            const next = new Set(prev);
                                                                            next.add(friend.xuid);
                                                                            return next;
                                                                        })
                                                                    }
                                                                />
                                                            </div>
                                                            <div className="flex-1 min-w-0">
                                                                <h3 className="text-white font-medium truncate text-sm">{friend.gamertag}</h3>
                                                                <p className="text-slate-400 text-xs truncate">{friend.presenceText}</p>
                                                            </div>
                                                            <div className="shrink-0 flex items-center gap-2">
                                                                <div className={`w-2 h-2 rounded-full ${friend.presenceState === 'Online' ? 'bg-green-500' : 'bg-slate-500'}`}></div>
                                                                <span className="text-xs text-slate-300 hidden sm:inline">{friend.presenceState}</span>
                                                            </div>
                                                        </div>
                                                    </Link>
                                                ))}
                                            </div>
                                        )}
                                    </div>
                                )}
                            </div>

                            {/* Steam Connection Card — only shown when Steam is not yet linked */}
                            {!steamId && (
                                <div className="mt-6 bg-black/50 border border-slate-700/40 rounded-xl p-5 backdrop-blur-sm">
                                    <div className="flex items-center gap-2.5 mb-4">
                                        <img
                                            src="https://community.cloudflare.steamstatic.com/public/shared/images/header/logo_steam.svg?t=962016"
                                            alt="Steam"
                                            className="h-5"
                                        />
                                        <h2 className="text-base font-bold text-white">Steam Connection</h2>
                                    </div>
                                    <div className="space-y-4">
                                        <p className="text-xs text-slate-400">Link your Steam account to see your game library.</p>
                                        <SteamLoginButton />
                                        <div className="relative flex items-center gap-2">
                                            <div className="flex-1 border-t border-white/10"></div>
                                            <span className="text-[10px] uppercase text-slate-500">or use username</span>
                                            <div className="flex-1 border-t border-white/10"></div>
                                        </div>
                                        <form onSubmit={handleResolveSteam} className="flex gap-2">
                                            <input
                                                type="text"
                                                value={vanityUrl}
                                                onChange={(e) => setVanityUrl(e.target.value)}
                                                placeholder="Steam username"
                                                className="flex-1 min-w-0 bg-white/5 border border-white/10 rounded-md px-3 py-2 text-sm text-white placeholder-slate-500 focus:outline-none focus:border-green-500 transition-colors"
                                            />
                                            <button
                                                type="submit"
                                                disabled={resolvingSteam || !vanityUrl.trim()}
                                                className="px-4 py-2 bg-green-600 hover:bg-green-700 disabled:opacity-40 disabled:cursor-not-allowed transition text-white rounded-md text-sm font-medium shrink-0"
                                            >
                                                {resolvingSteam ? '…' : 'Find'}
                                            </button>
                                        </form>
                                    </div>
                                </div>
                            )}

                            {/* PlayStation Connection Card */}
                            <div className="mt-6 bg-black/50 border border-slate-700/40 rounded-xl p-5 backdrop-blur-sm">
                                <div className="flex items-center gap-2.5 mb-4">
                                    <div className="w-5 h-5 bg-[#003087] rounded-full flex items-center justify-center">
                                        <span className="text-[10px] font-bold text-white">PS</span>
                                    </div>
                                    <h2 className="text-base font-bold text-white">PlayStation Library</h2>
                                </div>
                                
                                {isPsnLinked ? (
                                    <div className="space-y-4">
                                        <div className="flex items-center justify-between">
                                            <div>
                                                <p className="text-[10px] text-slate-500 uppercase font-bold">Connected as</p>
                                                <p className="text-sm font-medium text-white">{psnOnlineId || 'Unknown'}</p>
                                            </div>
                                            <div className="w-8 h-8 bg-green-500/10 border border-green-500/20 rounded-full flex items-center justify-center">
                                                <div className="w-2 h-2 bg-green-500 rounded-full animate-pulse" />
                                            </div>
                                        </div>
                                        <button
                                            onClick={handlePsnUnlink}
                                            className="w-full py-2 bg-red-500/10 hover:bg-red-500/20 text-red-400 border border-red-500/20 rounded-md text-xs font-medium transition-colors"
                                        >
                                            Disconnect Account
                                        </button>
                                    </div>
                                ) : (
                                    <div className="space-y-4">
                                        <p className="text-xs text-slate-400">Sony strictly whitelists official apps. To link:</p>
                                        <div className="bg-white/5 rounded-lg p-3 space-y-3">
                                            <div>
                                                <p className="text-[10px] font-bold text-slate-300 mb-1">Method A: OAuth Redirect (Simplest)</p>
                                                <ol className="text-[9px] text-slate-500 list-decimal ml-4">
                                                    <li>Click **Sign in to Sony**.</li>
                                                    <li>After login, copy the URL of the "blank" page.</li>
                                                    <li>Paste it below.</li>
                                                </ol>
                                            </div>
                                            <div className="border-t border-white/5 pt-2">
                                                <p className="text-[10px] font-bold text-slate-300 mb-1">Method B: SSO Token (Most Reliable)</p>
                                                <ol className="text-[9px] text-slate-500 list-decimal ml-4">
                                                    <li>Log in to PlayStation.com.</li>
                                                    <li>Visit <a href="https://ca.account.sony.com/api/v1/ssocookie" target="_blank" className="text-blue-400 hover:underline">this link</a>.</li>
                                                    <li>Copy the **npsso** value and paste it below.</li>
                                                </ol>
                                            </div>
                                        </div>
                                        
                                        <button
                                            onClick={() => {
                                                const loginUrl = `${window.location.origin}/api/psn/login`;
                                                window.open(loginUrl, '_blank', 'width=600,height=700');
                                            }}
                                            className="w-full py-2 bg-[#003087] hover:bg-[#003eb2] text-white rounded-md text-sm font-medium transition-colors flex items-center justify-center gap-2"
                                        >
                                            1. Sign in to Sony
                                        </button>
                                        <div className="relative flex items-center gap-2">
                                            <div className="flex-1 border-t border-white/10"></div>
                                            <span className="text-[10px] uppercase text-slate-500">Paste URL or Token</span>
                                            <div className="flex-1 border-t border-white/10"></div>
                                        </div>
                                        <form onSubmit={handlePsnUrlSubmit} className="space-y-2">
                                            <input
                                                type="text"
                                                value={psnUrl}
                                                onChange={(e) => setPsnUrl(e.target.value)}
                                                placeholder="Paste Redirect URL or NPSSO Token"
                                                className="w-full bg-white/5 border border-white/10 rounded-md px-3 py-2 text-sm text-white placeholder-slate-500 focus:outline-none focus:border-[#003087] transition-colors"
                                            />
                                            <button
                                                type="submit"
                                                disabled={linkingPsn || !psnUrl.trim()}
                                                className="w-full py-2 bg-slate-800 hover:bg-slate-700 disabled:opacity-40 disabled:cursor-not-allowed text-white rounded-md text-sm font-medium transition-colors"
                                            >
                                                {linkingPsn ? 'Linking...' : '2. Complete Link'}
                                            </button>
                                        </form>
                                    </div>
                                )}
                            </div>

                            {/* Recommended Games Card */}
                            {recommendedGames.length > 0 && (
                                <div className="mt-6 bg-black/50 border border-green-500/20 rounded-xl p-5 backdrop-blur-sm">
                                    <div className="flex items-center gap-2.5 mb-4">
                                        <svg className="w-5 h-5 text-green-500" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M5 3v4M3 5h4M6 17v4m-2-2h4m5-16l2.286 6.857L21 12l-5.714 2.143L13 21l-2.286-6.857L5 12l5.714-2.143L13 3z" /></svg>
                                        <h2 className="text-base font-bold text-white">Recommended Games</h2>
                                    </div>
                                    
                                    <div className="space-y-3">
                                        {recommendedGames.map((game, index) => (
                                            <div 
                                                key={index}
                                                onClick={() => handleRecommendedGameClick(game)}
                                                className="flex items-center gap-3 p-2 bg-white/5 border border-white/10 rounded-lg cursor-pointer hover:border-green-500/40 hover:bg-white/10 transition-colors"
                                            >
                                                <div className="w-12 h-16 rounded overflow-hidden shrink-0 bg-black/50 flex items-center justify-center">
                                                    <img 
                                                        src={
                                                            game.images?.find((img: any) => img?.type === 'BoxArt' || img?.type === 'Poster')?.url
                                                            || game.images?.[0]?.url
                                                            || game.boxArtUrl
                                                            || game.image
                                                            || 'https://via.placeholder.com/150'
                                                        }
                                                        alt={game.name || game.title || 'Recommended game'}
                                                        className="w-full h-full object-cover"
                                                    />
                                                </div>
                                                <div className="flex-1 min-w-0">
                                                    <h3 className="text-white text-sm font-semibold truncate leading-tight mb-1">{game.name || game.title || 'Unknown Game'}</h3>
                                                    <div className="flex flex-wrap gap-1 mb-1">
                                                        {game.metacritic && (
                                                            <span className="text-[9px] font-bold text-green-500 bg-green-500/10 px-1.5 py-0.5 rounded border border-green-500/20">
                                                                {game.metacritic}
                                                            </span>
                                                        )}
                                                        {typeof game.genres === 'string' && game.genres.split(',').map((genre: string) => (
                                                            <span key={genre} className="text-[9px] text-slate-400 bg-black/50 px-1.5 py-0.5 rounded border border-white/5">
                                                                {genre.trim()}
                                                            </span>
                                                        ))}
                                                    </div>
                                                    <div className="flex items-center gap-2">
                                                        <span className="text-[10px] uppercase font-bold text-slate-400 bg-black/50 px-1.5 py-0.5 rounded border border-white/5">
                                                            {game.platform || 'Unknown'}
                                                        </span>
                                                        {(game.developers?.[0] || game.publishers?.[0]) && (
                                                            <span className="text-[10px] text-slate-500 italic truncate">
                                                                {game.developers?.[0] || game.publishers?.[0]}
                                                            </span>
                                                        )}
                                                    </div>
                                                </div>
                                            </div>
                                        ))}
                                    </div>
                                </div>
                            )}
                        </div>

                    </div>

                </div>
            </div>
            <Footer />
            {gameDetails && (
                <GameDetails
                    game={{
                        title: (gameDetails.title as string) || 'Unknown',
                        image: (gameDetails.image as string) || '',
                        isXbox: gameDetails.isXbox as boolean | undefined,
                        isSteam: gameDetails.isSteam as boolean | undefined,
                        isPsn: gameDetails.isPsn as boolean | undefined,
                        psnPlatform: gameDetails.psnPlatform as string | undefined,
                        psnBronze: gameDetails.psnBronze as number | undefined,
                        psnSilver: gameDetails.psnSilver as number | undefined,
                        psnGold: gameDetails.psnGold as number | undefined,
                        psnPlatinum: gameDetails.psnPlatinum as number | undefined,
                        psnProgress: gameDetails.psnProgress as number | undefined,
                        developers: gameDetails.developers as string[] | undefined,
                        publishers: gameDetails.publishers as string[] | undefined,
                        released: gameDetails.released as string | undefined,
                        metacritic: gameDetails.metacritic as number | undefined,
                        genres: gameDetails.genres as string[] | undefined,
                    }}
                    platform={gameDetails.platform as string | undefined}
                    steamAppId={gameDetails.steamAppId as string | undefined}
                    playTime={(gameDetails.stats as { playTimeFormatted?: string })?.playTimeFormatted || '—'}
                    lastPlayed={(gameDetails.stats as { lastTimePlayed?: string })?.lastTimePlayed || (gameDetails.stats as { lastPlayedAt?: string })?.lastPlayedAt || 'Unknown'}
                    summary={(gameDetails.summary as string) || undefined}
                    achievements={((gameDetails.achievements as Array<{
                        id?: string; name?: string; description?: string; lockedDescription?: string;
                        mediaAssets?: Array<{ type?: string; url?: string }>;
                        progressState?: string; unlocked?: boolean; isUnlocked?: boolean;
                    }>) ?? []).map((a, i) => {
                        const isUnlocked = a.progressState === 'Achieved' || a.unlocked || a.isUnlocked;
                        return {
                            id: a.id || `ach-${i}`,
                            name: a.name || 'Achievement',
                            description: isUnlocked ? (a.description || a.lockedDescription) : (a.lockedDescription || a.description),
                            iconUrl: ((a as { iconUrl?: string }).iconUrl 
                                || (a.mediaAssets?.find((m: { type?: string }) => m.type === 'Icon')?.url))
                                ?? a.mediaAssets?.[0]?.url,
                            unlocked: isUnlocked,
                        };
                    })}
                    loadingAchievements={loadingDetails}
                    onClose={closeGameDetails}
                />
            )}
        </>
    );
};

export default Dashboard;
