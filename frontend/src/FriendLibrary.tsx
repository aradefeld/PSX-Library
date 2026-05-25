import { useEffect, useRef, useState } from 'react';
import { useNavigate, useLocation, useParams, Link } from 'react-router-dom';
import { ArrowLeft, ChevronDown } from 'lucide-react';
import { callFriendLibrary, callFriends, callGameDetails } from './services/backend';
import { mergeDetailImage, mergeDetailTitle } from './utils/gameDetailsMerge';
import Navbar from './components/layout/Navbar';
import Footer from './components/layout/Footer';
import LenisScroll from './components/layout/LenisScroll';
import GameCard from './components/layout/GameCard';
import GameDetails from './GameDetails';

interface Game {
    id: string;
    scid: string;
    title: string;
    image: string;
    playTime: string;
    minutesPlayed?: number;
    lastPlayedAt?: string;
    platform?: 'Steam' | 'Xbox' | 'Multi';
    isSteam?: boolean;
    isXbox?: boolean;
    isPsn?: boolean;
    steamAppId?: string;
    xboxScid?: string;
    developers?: string[];
    publishers?: string[];
    released?: string;
    metacritic?: number;
    genres?: string[];
}

interface Friend {
    xuid: string;
    gamertag: string;
    gamerpic: string;
    presenceState: string;
    presenceText: string;
    platform?: 'Steam' | 'Xbox';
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

const FriendLibrary = () => {
    const navigate = useNavigate();
    const location = useLocation();
    const { friendXuid } = useParams<{ friendXuid: string }>();
    const [games, setGames] = useState<Game[]>([]);
    const [visibleCount, setVisibleCount] = useState(0);
    const [isLoading, setIsLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);
    const [friends, setFriends] = useState<Friend[]>([]);
    const [friendsLoading, setFriendsLoading] = useState(true);
    const [friendsError, setFriendsError] = useState<string | null>(null);
    const [friendsCollapsed, setFriendsCollapsed] = useState(false);
    const [failedFriendAvatars, setFailedFriendAvatars] = useState<Set<string>>(new Set());
    const friendsListRef = useRef<HTMLDivElement>(null);
    const [gameDetails, setGameDetails] = useState<Record<string, unknown> | null>(null);
    const [loadingDetails, setLoadingDetails] = useState(false);
    const params = new URLSearchParams(location.search);
    const gamertag = params.get('gamertag') || 'Friend';
    const visibleGames = games.slice(0, visibleCount);

    const getAuthParams = () => {
        const urlParams = new URLSearchParams(location.search);
        let xstsToken = urlParams.get('xsts_token') || localStorage.getItem('xsts_token');
        let myXuid = urlParams.get('xuid') || localStorage.getItem('xuid');
        let uhs = urlParams.get('uhs') || localStorage.getItem('uhs');
        return { xstsToken, myXuid, uhs };
    };
    
    const handleGameClick = async (game: Game) => {
        if ((!game.scid && !game.steamAppId) || !friendXuid) return;
        const { xstsToken, uhs } = getAuthParams();
        if (!xstsToken || !uhs) return;
    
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
            isSteam: game.isSteam,
            isXbox: game.isXbox,
            isPsn: game.isPsn,
            developers: game.developers || [],
            publishers: game.publishers || [],
            released: game.released || '',
            metacritic: game.metacritic,
            genres: game.genres || []
        });
        setLoadingDetails(true);
    
        try {
            const data = await callGameDetails(xstsToken, friendXuid, uhs, game.scid, game.steamAppId, game.xboxScid);
            const parsed = typeof data === 'string' ? JSON.parse(data) : data;
            if (!parsed?.error) {
                setGameDetails((prev) => {
                    if (!prev) return prev;
                    const p = parsed as { platform?: string; steamAppId?: string; isSteam?: boolean; isXbox?: boolean; isPsn?: boolean; image?: unknown; title?: unknown; name?: unknown };
                    return {
                        ...prev,
                        ...parsed,
                        image: mergeDetailImage(p, (prev as { image?: string }).image),
                        title: mergeDetailTitle(p, (prev as { title?: string }).title),
                        platform: p.platform ?? prev.platform,
                        steamAppId: p.steamAppId ?? prev.steamAppId,
                        isSteam: p.isSteam ?? (prev as { isSteam?: boolean }).isSteam,
                        isXbox: p.isXbox ?? (prev as { isXbox?: boolean }).isXbox,
                        isPsn: p.isPsn ?? (prev as { isPsn?: boolean }).isPsn,
                        developers: (parsed as any).developers ?? (prev as any).developers,
                        publishers: (parsed as any).publishers ?? (prev as any).publishers,
                        released: (parsed as any).released ?? (prev as any).released,
                        metacritic: (parsed as any).metacritic ?? (prev as any).metacritic,
                        genres: (parsed as any).genres ?? (prev as any).genres,
                    };
                });
            }
        } catch (err) {
            console.error('Error fetching game details:', err);
        } finally {
            setLoadingDetails(false);
        }
    };
    
    const closeGameDetails = () => {
        setGameDetails(null);
    };

    useEffect(() => {
        const fetchFriendsData = async () => {
            const { xstsToken, uhs } = getAuthParams();
            if (!xstsToken || !uhs || !friendXuid) return;

            try {
                setFriendsLoading(true);
                setFriendsError(null);

                const response = await callFriends(xstsToken, friendXuid, uhs);
                const data = typeof response === 'string' ? JSON.parse(response) : response;

                if (data && data.people) {
                    const mappedFriends: Friend[] = data.people.map((person: any) => {
                        let pic = person.displayPicRaw;
                        if (!pic) {
                            pic = 'https://via.placeholder.com/150';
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
                            platform: person.platform === 'Steam' ? 'Steam' : 'Xbox',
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
    }, [location.search, friendXuid]);

    useEffect(() => {
        const fetchFriendLibrary = async () => {
            const urlParams = new URLSearchParams(location.search);
            let xstsToken = urlParams.get('xsts_token');
            let myXuid = urlParams.get('xuid');
            let uhs = urlParams.get('uhs');

            if (xstsToken && myXuid && uhs) {
                localStorage.setItem('xsts_token', xstsToken);
                localStorage.setItem('xuid', myXuid);
                localStorage.setItem('uhs', uhs);
            } else {
                xstsToken = localStorage.getItem('xsts_token');
                myXuid = localStorage.getItem('xuid');
                uhs = localStorage.getItem('uhs');
            }

            if (!xstsToken || !myXuid || !uhs || !friendXuid) {
                navigate('/');
                return;
            }

            try {
                setIsLoading(true);
                setError(null);
                setVisibleCount(0);

                const libraryData = await callFriendLibrary(xstsToken, myXuid, uhs, friendXuid);
                const parsedData = typeof libraryData === 'string'
                    ? JSON.parse(libraryData)
                    : libraryData;

                const transformedGames: Game[] = (parsedData.titles || [])
                    .map((title: any, index: number) => {
                        const minutesPlayed = parseInt(title.titleHistory?.minutesPlayed || '0', 10);
                        const hours = Math.floor(minutesPlayed / 60);
                        const mins = minutesPlayed % 60;
                        const playTime = hours > 0 ? `${hours}h ${mins}m` : `${mins}m`;

                        const image = title.images?.find((img: any) =>
                            img.type === 'BoxArt' || img.type === 'Poster'
                        )?.url || title.displayInfo?.imageIcon || 'https://placehold.co/300x400/000000/00ff00?text=No+Image';

                        const plat = title.platform || 'Xbox';
                        const tid = title.titleId != null ? String(title.titleId) : '';
                        const steamId =
                            title.steamAppId
                            || (plat === 'Steam' && /^\d+$/.test(tid) ? tid : undefined);
                        return {
                            id: title.titleId || `game-${index}`,
                            scid: title.serviceConfigId || title.titleId || '',
                            title: title.name || 'Unknown Game',
                            image,
                            playTime,
                            minutesPlayed,
                            platform: plat,
                            isSteam: title.isSteam ?? plat === 'Steam',
                            isXbox: title.isXbox,
                            isPsn: title.isPsn,
                            steamAppId: steamId,
                            xboxScid: title.xboxScid,
                            lastPlayedAt: title.titleHistory?.lastPlayedAt || (title.titleHistory?.lastTimePlayed ? title.titleHistory.lastTimePlayed : 'Unknown'),
                            developers: title.developers || [],
                            publishers: title.publishers || [],
                            released: title.released || '',
                            metacritic: title.metacritic,
                            genres: title.genres || []
                        };
                    })
                    .sort((a: Game, b: Game) => (b.minutesPlayed || 0) - (a.minutesPlayed || 0));

                setGames(transformedGames);
            } catch (err: any) {
                console.error('Error fetching friend library:', err);
                setError(err.message || 'Failed to load library. This user may have restricted access.');
            } finally {
                setIsLoading(false);
            }
        };

        fetchFriendLibrary();
    }, [friendXuid, location.search, navigate]);

    useEffect(() => {
        if (!isLoading && games.length > 0) {
            const batchSize = 5;
            let current = 0;

            const reveal = () => {
                current += batchSize;
                setVisibleCount(Math.min(current, games.length));
                if (current < games.length) {
                    requestAnimationFrame(reveal);
                }
            };

            const id = requestAnimationFrame(reveal);
            return () => cancelAnimationFrame(id);
        } else if (!isLoading) {
            setVisibleCount(games.length);
        }
    }, [isLoading, games]);

    return (
        <>
            <Navbar />
            <LenisScroll />
            <div className="min-h-screen bg-black pt-20 green-hero-gradient">
                <div className="max-w-7xl mx-auto px-6 md:px-16 lg:px-24 xl:px-32 py-12 relative z-10">
                    <div className="flex items-center gap-4 mb-8">
                        <Link
                            to="/dashboard"
                            className="flex items-center gap-2 text-green-500 hover:text-green-400 transition"
                        >
                            <ArrowLeft className="w-5 h-5" />
                            <span>Back to Dashboard</span>
                        </Link>
                    </div>
                    <h1 className="text-4xl font-semibold mb-8 text-white text-center">
                        <span className="text-green-500">{gamertag}'s Library</span>
                    </h1>
                    <div className="flex flex-col lg:flex-row lg:items-start lg:gap-6 w-full">
                        <div className="w-full max-w-5xl mx-auto lg:mx-0 lg:flex-1 lg:min-w-0">
                            <div className="bg-black/50 border border-green-500/20 rounded-xl p-8 backdrop-blur-sm">
                                <div className="mb-12">
                                    {isLoading ? (
                                        <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 gap-3 mb-8">
                                            {Array.from({ length: SKELETON_COUNT }).map((_, i) => (
                                                <SkeletonCard key={i} />
                                            ))}
                                        </div>
                                    ) : error ? (
                                        <div className="flex items-center justify-center py-12 flex-col gap-4">
                                            <div className="text-red-500 text-xl">{error}</div>
                                            <Link to="/dashboard" className="text-green-500 hover:underline">
                                                Return to Dashboard
                                            </Link>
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
                                                        <div className={`p-3 border rounded-lg bg-black/30 flex items-center gap-3 shrink-0 hover:border-green-500/40 transition cursor-pointer ${
                                                            friend.xuid === friendXuid ? 'border-green-500/60' : 'border-green-500/20'
                                                        }`}>
                                                            <div className="w-10 h-10 rounded-full overflow-hidden bg-green-500/20 flex items-center justify-center shrink-0">
                                                                <img
                                                                    src={failedFriendAvatars.has(friend.xuid) ? '/faviconx.png' : friend.gamerpic}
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
                                                            <span className={`text-[10px] font-bold px-1.5 py-0.5 rounded border ${
                                                                friend.platform === 'Steam'
                                                                    ? 'bg-[#1b2838] text-white border-[#2a475e]'
                                                                    : 'bg-[#107c10] text-white border-white/20'
                                                            }`}>
                                                                {friend.platform}
                                                            </span>
                                                        </div>
                                                    </Link>
                                                ))}
                                            </div>
                                        )}
                                    </div>
                                )}
                            </div>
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
                        developers: gameDetails.developers as string[] | undefined,
                        publishers: gameDetails.publishers as string[] | undefined,
                        released: gameDetails.released as string | undefined,
                        metacritic: gameDetails.metacritic as number | undefined,
                        genres: gameDetails.genres as string[] | undefined,
                    }}
                    platform={gameDetails.platform as string | undefined}
                    steamAppId={gameDetails.steamAppId as string | undefined}
                    playTime={(gameDetails.stats as { playTimeFormatted?: string })?.playTimeFormatted || '—'}
                    lastPlayed={(gameDetails.stats as { lastPlayedAt?: string })?.lastPlayedAt || 'Unknown'}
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
                            iconUrl: (a.mediaAssets?.find((m: { type?: string }) => m.type === 'Icon')?.url)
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

export default FriendLibrary;