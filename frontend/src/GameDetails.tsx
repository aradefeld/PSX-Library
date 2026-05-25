import { useEffect, useState } from 'react';
import { fetchGameGenres } from './services/backend';
import { mergeDetailImage } from './utils/gameDetailsMerge';


interface Achievement {
    id: string;
    name: string;
    description?: string;
    icon?: string;
    iconUrl?: string;
    unlocked?: boolean;
    isUnlocked?: boolean;
}

interface GameDetailsProps {
    game: {
        title: string;
        image: string;
        isXbox?: boolean;
        isSteam?: boolean;
        isPsn?: boolean;
        psnPlatform?: string;
        psnBronze?: number;
        psnSilver?: number;
        psnGold?: number;
        psnPlatinum?: number;
        psnProgress?: number;
        developers?: string[];
        publishers?: string[];
        released?: string;
        metacritic?: number;
        genres?: string[];
    };
    playTime: string;
    lastPlayed: string;
    /** When set to Steam or Multi (with steamAppId), shows “Open in Steam”. Hidden for Xbox / PlayStation. */
    platform?: string;
    /** Numeric Steam app id; required for the Steam launch link. */
    steamAppId?: string;
    summary?: string;
    achievements?: Achievement[];
    loadingAchievements?: boolean;
    onClose: () => void;
}

/** `isSteam` covers library rows from the API that flag Steam but omit `platform: "Steam"`. */
function shouldShowOpenInSteam(
    platform: string | undefined,
    steamAppId: string | undefined,
    isSteam?: boolean
): boolean {
    if (!steamAppId || !/^\d+$/.test(steamAppId.trim())) {
        return false;
    }
    // If it's flagged as a Steam game in our library, or marked as Steam/Multi platform, show the button.
    if (isSteam) return true;
    
    const p = (platform || '').toLowerCase().trim();
    return p === 'steam' || p === 'multi';
}

export default function GameDetails({ game, playTime, lastPlayed, platform, steamAppId, summary, achievements = [], loadingAchievements = false, onClose }: GameDetailsProps) {
    const [genres, setGenres] = useState<string[]>([]);
    const [loadingGenres, setLoadingGenres] = useState(true);
    const [steamLaunchAnimating, setSteamLaunchAnimating] = useState(false);
    const safeAchievements = achievements == null ? [] : (Array.isArray(achievements) ? achievements : []);
    const showSteamLaunch = shouldShowOpenInSteam(platform, steamAppId, game.isSteam);
    const steamRunHref = showSteamLaunch && steamAppId ? `steam://run/${steamAppId.trim()}` : null;
    const coverUrl = mergeDetailImage({ image: game.image }, game.image);

    const AchievementSkeleton = () => (
        <div className="flex items-center gap-3 p-2 rounded-lg bg-black/30 border border-green-500/10 animate-pulse">
            <div className="w-8 h-8 rounded bg-slate-600/50 shrink-0" />
            <div className="flex-1 min-w-0 space-y-1.5">
                <div className="h-3 bg-slate-600/50 rounded w-3/4" />
                <div className="h-2.5 bg-slate-600/50 rounded w-1/3" />
            </div>
        </div>
    );

    useEffect(() => {
        document.body.style.overflow = 'hidden';

        return () => {
            document.body.style.overflow = '';
        };
    }, []);

    useEffect(() => {
        setSteamLaunchAnimating(false);
    }, [game.title, steamAppId, platform]);

    return (
        <div
            className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 backdrop-blur-sm overflow-hidden"
            onClick={onClose}
            data-lenis-prevent
        >
            <div
                className="relative bg-black/90 border border-green-500/30 rounded-xl overflow-hidden max-w-4xl w-[90vw] max-h-[85vh] flex"
                onClick={(e) => e.stopPropagation()}
            >
                <button
                    onClick={onClose}
                    className="absolute top-4 right-4 w-10 h-10 flex items-center justify-center rounded-full bg-green-500 hover:bg-green-600 text-black text-xl font-bold transition"
                    aria-label="Close"
                >
                    &times;
                </button>
                <div className="flex-[2] min-h-0 border-l border-green-500/20 p-6 overflow-hidden">
                    <img
                        src={coverUrl}
                        alt={game.title}
                        className="w-32 h-40 object-cover rounded-lg mb-4"
                        onError={(e) => {
                            const target = e.target as HTMLImageElement;
                            target.src = 'https://placehold.co/128x160/000000/00ff00?text=No+Image';
                        }}
                        loading="lazy"
                    />
                    <div className="flex items-center gap-3 mb-2">
                        <h2 className="text-2xl font-bold text-white">{game.title}</h2>
                        {game.isPsn && game.psnPlatform && (
                            <span className="px-1.5 py-0.5 rounded bg-blue-500/20 border border-blue-500/30 text-blue-400 text-[10px] font-bold uppercase tracking-tight">
                                {game.psnPlatform}
                            </span>
                        )}
                    </div>
                    
                    {/* Platform Icons */}
                    <div className="flex gap-2 mb-4">
                        {game.isXbox && (
                             <div className="w-6 h-6 bg-[#107c10] rounded-full flex items-center justify-center border border-white/10" title="Xbox">
                                 <img src="https://upload.wikimedia.org/wikipedia/commons/f/f9/Xbox_one_logo.svg" className="w-4 h-4 invert" alt="Xbox" />
                             </div>
                        )}
                        {game.isSteam && (
                             <div className="w-6 h-6 bg-[#1b2838] rounded-full flex items-center justify-center border border-white/10" title="Steam">
                                 <svg className="w-4 h-4 text-white" viewBox="0 0 24 24" fill="currentColor">
                                     <path d="M12 .027c-3.793 0-7.228 1.944-9.157 5.093l5.31 2.2a3.52 3.52 0 011.693-.435c.083 0 .166.002.247.008l2.67-3.868c.023-.033.05-.062.08-.087.534-.442 1.341-.444 1.879-.004.542.443.742 1.154.516 1.76l-3.322 2.768a3.528 3.528 0 01.127 3.55l4.312 2.148c.03.015.056.036.078.062 1.144 1.3 1.156 3.238.28 4.547-.945 1.41-2.853 1.763-4.234.786l-4.233 2.112c.03.208.046.421.046.637 0 2.21-1.791 4.348-4 4.348S0 21.058 0 18.848c0-2.02 1.5-3.66 3.447-3.957l2.094-6.38a3.52 3.52 0 01-.137-3.593l-5.352-2.218C.105 4.148 0 5.568 0 7.027 0 13.654 5.373 19.027 12 19.027s12-5.373 12-12S18.627.027 12 .027" />
                                 </svg>
                             </div>
                        )}
                        {game.isPsn && (
                             <div className="w-6 h-6 bg-[#003087] rounded-full flex items-center justify-center border border-white/10" title="PlayStation">
                                 <img src="https://upload.wikimedia.org/wikipedia/commons/0/00/PlayStation_logo.svg" className="w-4 h-4 invert" alt="PSN" />
                             </div>
                        )}
                    </div>

                    {/* PSN Trophy Summary */}
                    {game.isPsn && (game.psnBronze !== undefined || game.psnProgress !== undefined) && (
                        <div className="mb-6 p-3 rounded-lg bg-blue-500/5 border border-blue-500/10">
                            <div className="flex items-center justify-between mb-2">
                                <span className="text-xs font-semibold text-blue-400 tracking-wider">TROPHY PROGRESS</span>
                                <span className="text-xs font-bold text-white">{game.psnProgress}%</span>
                            </div>
                            <div className="h-1.5 w-full bg-slate-800 rounded-full overflow-hidden mb-3">
                                <div className="h-full bg-blue-500 transition-all duration-500" style={{ width: `${game.psnProgress}%` }} />
                            </div>
                            <div className="flex items-center gap-4">
                                <div className="flex items-center gap-1.5" title="Platinum">
                                    <div className="w-2.5 h-2.5 rounded-full bg-[#E5E4E2] shadow-[0_0_8px_rgba(229,228,226,0.5)]" />
                                    <span className="text-xs font-bold text-white">{game.psnPlatinum}</span>
                                </div>
                                <div className="flex items-center gap-1.5" title="Gold">
                                    <div className="w-2.5 h-2.5 rounded-full bg-[#FFD700] shadow-[0_0_8px_rgba(255,215,0,0.5)]" />
                                    <span className="text-xs font-bold text-white">{game.psnGold}</span>
                                </div>
                                <div className="flex items-center gap-1.5" title="Silver">
                                    <div className="w-2.5 h-2.5 rounded-full bg-[#C0C0C0] shadow-[0_0_8px_rgba(192,192,192,0.5)]" />
                                    <span className="text-xs font-bold text-white">{game.psnSilver}</span>
                                </div>
                                <div className="flex items-center gap-1.5" title="Bronze">
                                    <div className="w-2.5 h-2.5 rounded-full bg-[#CD7F32] shadow-[0_0_8px_rgba(205,127,50,0.5)]" />
                                    <span className="text-xs font-bold text-white">{game.psnBronze}</span>
                                </div>
                            </div>
                        </div>
                    )}
                    
                    {/* Genres Section */}
                    <div className="flex flex-wrap gap-2 mb-4">
                        {(game.genres && game.genres.length > 0) ? (
                            game.genres.map((genre) => (
                                <span 
                                    key={genre}
                                    className="px-2.5 py-0.5 rounded-full bg-green-500/10 border border-green-500/20 text-green-400 text-xs font-medium"
                                >
                                    {genre}
                                </span>
                            ))
                        ) : null}
                    </div>

                    {/* Meta Info Grid */}
                    {(game.metacritic || game.released || (game.developers && game.developers.length > 0) || (game.publishers && game.publishers.length > 0)) ? (
                        <div className="grid grid-cols-2 gap-4 mb-6 p-4 rounded-xl bg-white/5 border border-white/10">
                            {game.metacritic && (
                                <div>
                                    <p className="text-[10px] text-slate-500 uppercase font-bold mb-1 tracking-wider">Metacritic</p>
                                    <div className={`inline-flex items-center justify-center w-8 h-8 rounded font-bold text-sm border ${
                                        game.metacritic >= 75 ? 'bg-green-500/20 border-green-500/40 text-green-500' :
                                        game.metacritic >= 50 ? 'bg-yellow-500/20 border-yellow-500/40 text-yellow-500' :
                                        'bg-red-500/20 border-red-500/40 text-red-500'
                                    }`}>
                                        {game.metacritic}
                                    </div>
                                </div>
                            )}
                            {game.released && (
                                <div>
                                    <p className="text-[10px] text-slate-500 uppercase font-bold mb-1 tracking-wider">Released</p>
                                    <p className="text-sm text-white font-medium">
                                        {new Date(game.released).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' })}
                                    </p>
                                </div>
                            )}
                            {game.developers && game.developers.length > 0 && (
                                <div className="col-span-2">
                                    <p className="text-[10px] text-slate-500 uppercase font-bold mb-1 tracking-wider">Developers</p>
                                    <p className="text-sm text-white font-medium">{game.developers.join(', ')}</p>
                                </div>
                            )}
                            {game.publishers && game.publishers.length > 0 && (
                                <div className="col-span-2">
                                    <p className="text-[10px] text-slate-500 uppercase font-bold mb-1 tracking-wider">Publishers</p>
                                    <p className="text-sm text-white font-medium">{game.publishers.join(', ')}</p>
                                </div>
                            )}
                        </div>
                    ) : null}

                    <div className="space-y-2 text-slate-300">
                        <p><span className="text-green-500">Play time:</span> {playTime}</p>
                        {showSteamLaunch && steamRunHref && (
                            <div className="pt-1 pb-1">
                                <button
                                    type="button"
                                    disabled={steamLaunchAnimating}
                                    onClick={() => {
                                        if (steamLaunchAnimating) return;
                                        setSteamLaunchAnimating(true);
                                        window.setTimeout(() => {
                                            window.location.assign(steamRunHref);
                                        }, 280);
                                    }}
                                    className={[
                                        'inline-flex items-center justify-center gap-2 rounded-lg border px-3 py-2 text-sm font-medium text-white transition-all duration-200 select-none',
                                        'bg-[#1b2838] border-[#2a475e] hover:bg-[#2a475e] disabled:opacity-90',
                                        steamLaunchAnimating
                                            ? 'scale-95 shadow-[0_0_0_3px_rgba(102,192,244,0.45)] animate-pulse'
                                            : 'active:scale-95 hover:scale-[1.02]',
                                    ].join(' ')}
                                >
                                    <span
                                        className={`h-1.5 w-1.5 rounded-full bg-[#66c0f4] ${steamLaunchAnimating ? 'animate-ping' : ''}`}
                                        aria-hidden
                                    />
                                    {steamLaunchAnimating ? 'Opening Steam…' : 'Open in Steam'}
                                </button>
                                <p className="text-[11px] text-slate-500 mt-1.5 leading-snug">
                                    Opens the Steam client on this device. Requires Steam for Windows or macOS.
                                </p>
                            </div>
                        )}
                        <p>
                            <span className="text-green-500">Last played:</span> {(() => {
                                if (!lastPlayed || lastPlayed === 'Unknown' || lastPlayed === '') return 'Never';
                                try {
                                    const date = new Date(lastPlayed);
                                    if (isNaN(date.getTime())) return 'Never';
                                    return date.toLocaleDateString(undefined, { 
                                        year: 'numeric', 
                                        month: 'long', 
                                        day: 'numeric' 
                                    });
                                } catch (e) {
                                    return 'Never';
                                }
                            })()}
                        </p>
                    </div>
                </div>
                <div className="flex-[1] flex flex-col min-h-0 border-l border-green-500/20 p-12">
                    <h3 className="text-lg font-semibold text-green-500 mb-4 shrink-0">
                        {summary ? 'Game Summary' : 'Achievements'}
                    </h3>
                    <div
                        className="flex-1 min-h-0 overflow-y-auto scrollbar-hide space-y-3 pr-2 overscroll-contain touch-pan-y transition-opacity duration-300"
                        data-lenis-prevent
                    >
                        {summary ? (
                            <p className="text-slate-300 text-sm leading-relaxed">{summary}</p>
                        ) : loadingAchievements ? (
                            <div className="space-y-3" role="status" aria-label="Loading achievements">
                                {Array.from({ length: 6 }).map((_, i) => (
                                    <AchievementSkeleton key={i} />
                                ))}
                            </div>
                        ) : safeAchievements.length === 0 ? (
                            <p className="text-slate-400 text-sm">No achievements data available.</p>
                        ) : (
                            <div className="space-y-3 animate-fadeIn">
                                {safeAchievements.map((a) => {
                                    const iconSrc = a.icon || a.iconUrl || 'https://placehold.co/32/334155/64748b?text=?';
                                    const isUnlocked = a.unlocked ?? a.isUnlocked ?? false;
                                    return (
                                        <div
                                            key={a.id}
                                            className={`flex items-center gap-3 p-2 rounded-lg border overflow-hidden ${
                                                isUnlocked ? 'achievement-unlocked' : 'bg-black/30 border-green-500/10'
                                            }`}
                                        >
                                            <img
                                                src={iconSrc}
                                                alt=""
                                                className="w-8 h-8 rounded object-cover shrink-0"
                                                loading="lazy"
                                                onError={(e) => {
                                                    const target = e.target as HTMLImageElement;
                                                    target.src = 'https://placehold.co/32/334155/64748b?text=?';
                                                }}
                                            />
                                            <div className="min-w-0 flex-1">
                                                <p className="text-white text-sm font-medium truncate">{a.name}</p>
                                                <p className="text-slate-400 text-xs">{isUnlocked ? 'Unlocked' : 'Locked'}</p>
                                                {a.description && (
                                                    <p className="text-slate-500 text-xs mt-0.5 line-clamp-2">{a.description}</p>
                                                )}
                                            </div>
                                        </div>
                                    );
                                })}
                            </div>
                        )}
                    </div>
                </div>
            </div>
        </div>
    );
}