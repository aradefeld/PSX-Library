import { useEffect, useRef, useState } from 'react';
import { useNavigate, useLocation, Link } from 'react-router-dom';
import { ChevronDown } from 'lucide-react';
import { callFriends } from './services/backend';
import Navbar from './components/layout/Navbar';
import Footer from './components/layout/Footer';
import LenisScroll from './components/layout/LenisScroll';


interface Friend {
    xuid: string;
    gamertag: string;
    gamerpic: string;
    presenceState: string;
    presenceText: string;
    platform?: 'Steam' | 'Xbox';
}

const Friends = () => {
    const navigate = useNavigate();
    const location = useLocation();
    const [friends, setFriends] = useState<Friend[]>([]);
    const [isLoading, setIsLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);
    const [failedFriendAvatars, setFailedFriendAvatars] = useState<Set<string>>(new Set());
    const [friendsCollapsed, setFriendsCollapsed] = useState(false);
    const friendsListRef = useRef<HTMLDivElement>(null);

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
                navigate('/');
                return;
            }

            try {
                setIsLoading(true);
                setError(null);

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
                setError(err.message || 'Failed to load friends');
            } finally {
                setIsLoading(false);
            }
        };

        fetchFriendsData();
    }, [location.search, navigate]);

    return (
        <>
            <Navbar />
            <LenisScroll />
            <div className="min-h-screen bg-black pt-20 green-hero-gradient">
                <div className="max-w-4xl mx-auto px-6 md:px-16 lg:px-24 xl:px-32 py-12 relative z-10">
                    <h1 className="text-4xl font-semibold mb-8 text-white">
                        <span className="text-green-500">Friends</span>
                    </h1>
                    <div className="bg-black/50 border border-green-500/20 rounded-xl overflow-hidden backdrop-blur-sm flex flex-col max-h-[min(85vh,700px)]">
                        <button
                            type="button"
                            onClick={() => setFriendsCollapsed(!friendsCollapsed)}
                            className="sticky top-0 z-10 shrink-0 w-full flex items-center justify-between p-4 text-left hover:bg-green-500/5 transition bg-black/50 backdrop-blur-sm"
                        >
                            <h2 className="text-xl font-semibold text-white">Your Friends</h2>
                            <ChevronDown className={`w-5 h-5 text-green-500 transition-transform shrink-0 ${friendsCollapsed ? '-rotate-90' : ''}`} />
                        </button>
                        {!friendsCollapsed && (
                            <div className="flex-1 min-h-0 flex flex-col overflow-hidden px-4 pb-4">
                                {isLoading ? (
                                    <div className="text-green-500 py-4">Loading friends...</div>
                                ) : error ? (
                                    <div className="text-red-500 py-4">{error}</div>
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
            <Footer />
        </>
    );
};

export default Friends;