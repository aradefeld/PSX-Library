import { useState, useEffect } from "react";

interface GameCardProps {
    title: string;
    image: string;
    playTime: string;
    platform?: 'Steam' | 'Xbox' | 'PSN' | 'Multi';
    isSteam?: boolean;
    isXbox?: boolean;
    isPsn?: boolean;
    appId?: string;
    metacritic?: number;
    developers?: string[];
    publishers?: string[];
    released?: string;
    onClick: () => void;
}

const GameCard = ({ title, image, playTime, platform, isSteam, isXbox, isPsn, appId, metacritic, developers, publishers, released, onClick }: GameCardProps) => {
    const [currentSrc, setCurrentSrc] = useState(image);
    const [fallbackIndex, setFallbackIndex] = useState(0);

    const fallbacks = (platform === 'Steam' || platform === 'Multi') && appId ? [
        `https://cdn.cloudflare.steamstatic.com/steam/apps/${appId}/library_600x900.jpg`,
        `https://cdn.cloudflare.steamstatic.com/steam/apps/${appId}/library_600x900_2x.jpg`,
        `https://cdn.cloudflare.steamstatic.com/steam/apps/${appId}/library_hero.jpg`,
        `https://cdn.cloudflare.steamstatic.com/steam/apps/${appId}/capsule_616x353.jpg`,
        `https://cdn.cloudflare.steamstatic.com/steam/apps/${appId}/header.jpg`,
        'https://placehold.co/300x400/000000/00ff00?text=No+Image'
    ] : ['https://placehold.co/300x400/000000/00ff00?text=No+Image'];

    useEffect(() => {
        setCurrentSrc(image);
        setFallbackIndex(0);
    }, [image]);

    const handleImageError = () => {
        if ((platform === 'Steam' || platform === 'Multi') && appId && fallbackIndex < fallbacks.length - 1) {
            const nextIndex = fallbackIndex + 1;
            setFallbackIndex(nextIndex);
            if (fallbacks[nextIndex] === currentSrc) {
                if (nextIndex < fallbacks.length - 1) {
                    setFallbackIndex(nextIndex + 1);
                    setCurrentSrc(fallbacks[nextIndex + 1]);
                } else {
                    setCurrentSrc('https://via.placeholder.com/300x400/000000/00ff00?text=No+Image');
                }
            } else {
                setCurrentSrc(fallbacks[nextIndex]);
            }
        } else {
            setCurrentSrc('https://via.placeholder.com/300x400/000000/00ff00?text=No+Image');
        }
    };

    return (
        <div
        className="bg-black/50 border border-green-500/20 rounded-lg overflow-hidden hover:border-green-500/40 transition-all duration-300 hover:scale-105 cursor-pointer relative"
        onClick={onClick}
    >
            {/* Platform Badge */}
            {/* Platform Labels */}
            <div className="absolute top-2 right-2 z-10 flex flex-col items-end gap-1.5">
                {platform && (
                    <div className={`px-1.5 py-0.5 rounded text-[9px] font-bold uppercase tracking-wider shadow-lg bg-black/60 backdrop-blur-md border ${
                        platform === 'Steam' ? 'text-blue-400 border-blue-500/30' : 
                        platform === 'PSN' ? 'text-indigo-400 border-indigo-500/30' :
                        platform === 'Multi' ? 'text-green-400 border-green-500/30' :
                        'text-green-400 border-green-500/30'
                    }`}>
                        {platform === 'Multi' ? 'Cross-Play' : platform}
                    </div>
                )}
                {metacritic !== undefined && metacritic !== null && (
                    <div className={`px-1.5 py-0.5 rounded text-[10px] font-black shadow-lg bg-black/60 backdrop-blur-md border border-white/20 ${
                        metacritic >= 75 ? 'text-green-500 border-green-500/40' :
                        metacritic >= 50 ? 'text-yellow-500 border-yellow-500/40' :
                        'text-red-500 border-red-500/40'
                    }`}>
                        {metacritic}
                    </div>
                )}
            </div>

            <div className="relative w-full aspect-[3/4] overflow-hidden">
                <img 
                    src={currentSrc} 
                    alt={title}
                    className="w-full h-full object-cover"
                    onError={handleImageError}
                    referrerPolicy="no-referrer"
                    loading="lazy"
                />
                {/* Gradient overlay for better text readability */}
                <div className="absolute inset-0 bg-gradient-to-t from-black/80 via-transparent to-transparent" />
            </div>
            
            {/* Game Info */}
            <div className="p-2">
                <h3 className="text-white font-semibold text-xs mb-0.5 line-clamp-1">
                    {title}
                </h3>
                <div className="flex flex-col gap-0.5">
                    <div className="flex items-center justify-between gap-1">
                        <span className="text-green-500 text-[10px] font-medium truncate">
                            ⏱️ {playTime}
                        </span>
                        {released && (
                            <span className="text-slate-400 text-[9px] shrink-0">
                                {new Date(released).getFullYear()}
                            </span>
                        )}
                    </div>
                    {(developers?.[0] || publishers?.[0]) && (
                        <p className="text-slate-300 text-[9px] line-clamp-1 italic">
                            {developers?.[0] || publishers?.[0]}
                        </p>
                    )}
                </div>
            </div>
        </div>
    );
};

export default GameCard;