interface AuthLoadingScreenProps {
    message?: string;
}

const AuthLoadingScreen = ({ message = 'Signing you in...' }: AuthLoadingScreenProps) => {
    return (
        <div className="flex flex-col items-center justify-center min-h-screen bg-black">
            <div className="relative flex items-center justify-center">
                {/* Outer slow-rotating gradient ring */}
                <div
                    className="absolute rounded-full"
                    style={{
                        width: '220px',
                        height: '220px',
                        background: 'conic-gradient(from 0deg, #3b82f6, #22c55e, #3b82f6)',
                        animation: 'spin 3s linear infinite',
                        opacity: 0.6,
                    }}
                />
                {/* Mask to make it a ring */}
                <div
                    className="absolute rounded-full bg-black"
                    style={{ width: '200px', height: '200px' }}
                />
                {/* Pulsing glow layer */}
                <div
                    className="absolute rounded-full"
                    style={{
                        width: '180px',
                        height: '180px',
                        background: 'radial-gradient(circle, rgba(59,130,246,0.25) 0%, rgba(34,197,94,0.1) 60%, transparent 100%)',
                        animation: 'pulse 2s ease-in-out infinite',
                    }}
                />
                {/* Favicon */}
                <img
                    src="/faviconx.png"
                    alt="Loading"
                    className="relative z-10 select-none"
                    style={{
                        width: '140px',
                        height: '140px',
                        objectFit: 'contain',
                        animation: 'logoPulse 2s ease-in-out infinite',
                        filter: 'drop-shadow(0 0 18px rgba(59,130,246,0.5))',
                    }}
                />
            </div>

            {/* Text */}
            <div className="mt-10 flex flex-col items-center gap-2">
                <p className="text-white text-base font-medium tracking-wide">{message}</p>
                {/* Animated dots */}
                <div className="flex gap-1.5 mt-1">
                    {[0, 1, 2].map((i) => (
                        <span
                            key={i}
                            className="block w-1.5 h-1.5 rounded-full bg-blue-400"
                            style={{
                                animation: `dotBounce 1.2s ease-in-out ${i * 0.2}s infinite`,
                            }}
                        />
                    ))}
                </div>
            </div>

            <style>{`
                @keyframes logoPulse {
                    0%, 100% { transform: scale(1);   opacity: 1;    }
                    50%       { transform: scale(1.07); opacity: 0.85; }
                }
                @keyframes dotBounce {
                    0%, 80%, 100% { transform: translateY(0);    opacity: 0.4; }
                    40%           { transform: translateY(-6px);  opacity: 1;   }
                }
                @keyframes pulse {
                    0%, 100% { opacity: 0.4; transform: scale(1);    }
                    50%      { opacity: 0.9; transform: scale(1.08);  }
                }
            `}</style>
        </div>
    );
};

export default AuthLoadingScreen;
